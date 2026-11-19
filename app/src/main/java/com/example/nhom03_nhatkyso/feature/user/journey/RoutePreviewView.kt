package com.example.nhom03_nhatkyso.feature.user.journey

import android.content.Context
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.domain.model.ActivityLocationPoint
import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import kotlin.math.cos
import kotlin.math.min

/** Xem trước hình học của các điểm GPS, không phải bản đồ đường phố. */
class RoutePreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val font = ResourcesCompat.getFont(context, R.font.inter_semibold)
    private val ink = ContextCompat.getColor(context, R.color.nks_navy)
    private val blue = ContextCompat.getColor(context, R.color.nks_accent)
    private val line = ContextCompat.getColor(context, R.color.nks_line)
    private val muted = ContextCompat.getColor(context, R.color.nks_secondary)
    private var route = emptyList<ActivityLocationPoint>()
    private var moments = emptyList<MomentEntry>()
    private val thumbnails = mutableMapOf<String, Bitmap>()
    private val hitBoxes = mutableListOf<Pair<RectF, MomentEntry>>()
    var onMomentClick: ((MomentEntry) -> Unit)? = null

    fun setRoute(points: List<ActivityLocationPoint>, photos: List<MomentEntry>) {
        route = points.filter { it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }
            .sortedBy { it.recordedAt }
        moments = photos.filter { it.latitude != null && it.longitude != null &&
                it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }.take(8)
        val wanted = moments.map { it.photoUri }.toSet()
        thumbnails.keys.toList().filterNot { it in wanted }.forEach { uri ->
            thumbnails.remove(uri)?.recycle()
        }
        moments.forEach { moment ->
            if (moment.photoUri !in thumbnails) {
                decodeThumbnail(moment.photoUri)?.let { thumbnails[moment.photoUri] = it }
            }
        }
        invalidate()
    }

    private fun decodeThumbnail(value: String): Bitmap? = try {
        val uri = android.net.Uri.parse(value)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > 128 || bounds.outHeight / sample > 128) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    } catch (_: Exception) {
        null
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(243, 247, 255))
        val w = width.toFloat()
        val h = height.toFloat()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1f)
        paint.color = line
        for (i in 1..5) {
            val x = w * i / 6f
            val y = h * i / 6f
            canvas.drawLine(x, 0f, x, h, paint)
            canvas.drawLine(0f, y, w, y, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = muted
        paint.typeface = font
        paint.textSize = dp(11f)
        canvas.drawText("SƠ ĐỒ TUYẾN GPS", dp(18f), dp(28f), paint)

        hitBoxes.clear()
        if (route.isEmpty()) {
            paint.color = muted
            paint.textSize = dp(14f)
            canvas.drawText("Chưa có điểm GPS cho hành trình này", dp(20f), h / 2f, paint)
            return
        }
        val validCoords = route.map { it.latitude to it.longitude } +
                moments.mapNotNull { m ->
                    if (m.latitude != null && m.longitude != null) m.latitude to m.longitude else null
                }
        val midLat = (validCoords.minOf { it.first } + validCoords.maxOf { it.first }) / 2.0
        val cosLat = cos(Math.toRadians(midLat)).coerceAtLeast(0.01)
        val minX = validCoords.minOf { it.second * cosLat }
        val maxX = validCoords.maxOf { it.second * cosLat }
        val minY = validCoords.minOf { it.first }
        val maxY = validCoords.maxOf { it.first }
        val rangeX = (maxX - minX).coerceAtLeast(0.00006)
        val rangeY = (maxY - minY).coerceAtLeast(0.00006)
        val pad = dp(42f)
        val scale = min((w - pad * 2) / rangeX, (h - pad * 2) / rangeY)
        fun screen(lat: Double, lon: Double): Pair<Float, Float> =
            ((w / 2 + (lon * cosLat - (minX + maxX) / 2) * scale).toFloat()) to
                    ((h / 2 - (lat - (minY + maxY) / 2) * scale).toFloat())
        val path = Path()
        route.forEachIndexed { index, point ->
            val (x, y) = screen(point.latitude, point.longitude)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = Color.WHITE
        paint.strokeWidth = dp(10f)
        canvas.drawPath(path, paint)
        paint.color = blue
        paint.strokeWidth = dp(5f)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        val first = screen(route.first().latitude, route.first().longitude)
        val last = screen(route.last().latitude, route.last().longitude)
        drawMarker(canvas, first.first, first.second, "A")
        if (route.size > 1) drawMarker(canvas, last.first, last.second, "B")
        moments.forEach { moment ->
            val (x, y) = screen(moment.latitude!!, moment.longitude!!)
            val markerX = x.coerceIn(dp(38f), w - dp(38f))
            val top = if (y >= dp(90f)) y - dp(78f) else y + dp(20f)
            val box = RectF(markerX - dp(33f), top, markerX + dp(33f), top + dp(60f))
            paint.style = Paint.Style.STROKE
            paint.color = blue
            paint.strokeWidth = dp(2f)
            canvas.drawLine(x, y, markerX, if (top < y) box.bottom else box.top, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            canvas.drawRoundRect(box, dp(10f), dp(10f), paint)
            val photo = thumbnails[moment.photoUri]
            if (photo != null) {
                val dst = RectF(box.left + dp(3f), box.top + dp(3f),
                    box.right - dp(3f), box.bottom - dp(3f))
                val side = min(photo.width, photo.height)
                val src = Rect((photo.width - side) / 2, (photo.height - side) / 2,
                    (photo.width + side) / 2, (photo.height + side) / 2)
                canvas.save()
                val clip = Path().apply {
                    addRoundRect(dst, dp(8f), dp(8f), Path.Direction.CW)
                }
                canvas.clipPath(clip)
                paint.isFilterBitmap = true
                canvas.drawBitmap(photo, src, dst, paint)
                canvas.restore()
            } else {
                paint.color = blue
                paint.textSize = dp(22f)
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("✦", markerX, box.centerY() + dp(7f), paint)
                paint.textAlign = Paint.Align.LEFT
            }
            paint.style = Paint.Style.STROKE
            paint.color = line
            paint.strokeWidth = dp(1f)
            canvas.drawRoundRect(box, dp(10f), dp(10f), paint)
            paint.style = Paint.Style.FILL
            hitBoxes.add(RectF(box).apply { inset(-dp(8f), -dp(8f)) } to moment)
        }
    }

    private fun drawMarker(canvas: Canvas, x: Float, y: Float, text: String) {
        paint.style = Paint.Style.FILL
        paint.color = ink
        canvas.drawCircle(x, y, dp(16f), paint)
        paint.color = Color.WHITE
        paint.typeface = font
        paint.textSize = dp(14f)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(text, x, y + dp(5f), paint)
        paint.textAlign = Paint.Align.LEFT
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val hit = hitBoxes.asReversed().firstOrNull { it.first.contains(event.x, event.y) }
            if (hit != null) {
                onMomentClick?.invoke(hit.second)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDetachedFromWindow() {
        thumbnails.values.forEach { it.recycle() }
        thumbnails.clear()
        super.onDetachedFromWindow()
    }
}
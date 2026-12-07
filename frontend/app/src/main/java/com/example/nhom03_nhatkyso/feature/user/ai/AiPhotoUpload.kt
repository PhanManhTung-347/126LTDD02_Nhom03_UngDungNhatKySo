package com.example.nhom03_nhatkyso.feature.user.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

object AiPhotoUpload {
    // Đây là giới hạn của ứng dụng, không phải mức tối đa của Gemini.
    private const val MAX_SOURCE_BYTES = 20 * 1024 * 1024
    private const val MAX_UPLOAD_BYTES = 2 * 1024 * 1024
    private const val MAX_EDGE = 1280

    suspend fun jpeg(context: Context, value: String): ByteArray = withContext(Dispatchers.IO) {
        val uri = Uri.parse(value)
        require(uri.scheme in setOf("content", "file")) { "Đường dẫn ảnh không hợp lệ." }
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            ByteArrayOutputStream().use { out ->
                val buffer = ByteArray(8192)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val size = stream.read(buffer)
                    if (size < 0) break
                    require(out.size().toLong() + size <= MAX_SOURCE_BYTES) { "Ảnh quá 20 MB. Hãy chọn ảnh nhỏ hơn." }
                    out.write(buffer, 0, size)
                }
                out.toByteArray()
            }
        } ?: throw AiUserException("Không mở được ảnh. Hãy chọn lại ảnh.")
        require(bytes.isNotEmpty()) { "Ảnh đang chọn không có dữ liệu." }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0 &&
                bounds.outWidth.toLong() * bounds.outHeight <= 50_000_000L) {
            "Ảnh không đọc được hoặc vượt 50 megapixel."
        }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: throw AiUserException("Không giải mã được ảnh.")
        try {
            val orientation = try {
                ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )
            } catch (_: java.io.IOException) { ExifInterface.ORIENTATION_NORMAL }
            val matrix = Matrix().apply {
                when (orientation) {
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                    ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                    ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
                }
            }
            if (!matrix.isIdentity) {
                val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                if (rotated !== bitmap) { bitmap.recycle(); bitmap = rotated }
            }
            currentCoroutineContext().ensureActive()
            // Render vào bitmap mới, rồi tạo JPEG mới: không sao chép EXIF/GPS gốc.
            val clean = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            try {
                Canvas(clean).apply { drawColor(Color.WHITE); drawBitmap(bitmap, 0f, 0f, null) }
                val result = ByteArrayOutputStream().use { out ->
                    check(clean.compress(Bitmap.CompressFormat.JPEG, 85, out)) { "Không chuẩn bị được ảnh." }
                    out.toByteArray()
                }
                require(result.size <= MAX_UPLOAD_BYTES) { "Ảnh sau xử lý vẫn quá lớn. Hãy chọn ảnh khác." }
                result
            } finally { clean.recycle() }
        } finally { bitmap.recycle() }
    }
}
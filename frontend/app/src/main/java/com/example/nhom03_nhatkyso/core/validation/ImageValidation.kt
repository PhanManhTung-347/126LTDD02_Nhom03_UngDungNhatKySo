package com.example.nhom03_nhatkyso.core.validation

import kotlinx.coroutines.CancellationException

import kotlinx.coroutines.launch

import androidx.lifecycle.lifecycleScope

import androidx.lifecycle.LifecycleOwner

import android.widget.ImageView

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

object ImageValidation {
    fun preview(owner: LifecycleOwner, image: ImageView, value: String): kotlinx.coroutines.Job {
        image.tag = value
        image.setImageDrawable(null)
        val context = image.context.applicationContext
        return owner.lifecycleScope.launch {
            val bitmap = try {
                withContext(Dispatchers.IO) {
                    val uri = Uri.parse(value)
                    val resolver = context.contentResolver
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    require(options.outWidth > 0 && options.outHeight > 0)
                    var sample = 1
                    while (options.outWidth / sample > 1024 || options.outHeight / sample > 1024) sample *= 2
                    options.inJustDecodeBounds = false
                    options.inSampleSize = sample
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                }
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
            if (image.tag == value) {
                if (bitmap != null) image.setImageBitmap(bitmap)
                else image.setImageResource(android.R.drawable.ic_menu_report_image)
            }
        }
    }
    private const val MAX_BYTES = 20L * 1024 * 1024
    suspend fun check(context: Context, value: String) = withContext(Dispatchers.IO) {
        NksValidation.requireValid(NksValidation.photoUri(value))
        val uri = Uri.parse(value)
        val resolver = context.applicationContext.contentResolver
        resolver.getType(uri)?.let { require(it.startsWith("image/")) { "Tệp đã chọn không phải ảnh." } }
        val buffer = ByteArray(8192)
        var total = 0L
        requireNotNull(resolver.openInputStream(uri)) { "Không mở được ảnh." }.use { stream ->
            while (true) {
                coroutineContext.ensureActive()
                val n = stream.read(buffer)
                if (n < 0) break
                total += n
                require(total <= MAX_BYTES) { "Mỗi ảnh tối đa 20 MB." }
            }
        }
        require(total > 0) { "Tệp ảnh rỗng." }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        requireNotNull(resolver.openInputStream(uri)) { "Không đọc được ảnh." }.use {
            BitmapFactory.decodeStream(it, null, options)
        }
        require(options.outWidth > 0 && options.outHeight > 0) { "Tệp không phải ảnh Android đọc được." }
        require(options.outWidth.toLong() * options.outHeight <= 50_000_000L) { "Ảnh quá lớn, hãy chọn ảnh dưới 50 megapixel." }
    }
}
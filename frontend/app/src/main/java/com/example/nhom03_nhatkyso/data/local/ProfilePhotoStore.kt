package com.example.nhom03_nhatkyso.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

class ProfilePhotoStore(context: Context) {
    private val app = context.applicationContext
    private val root = File(app.filesDir, "profile_avatars")

    suspend fun importPhoto(userId: String, source: String): String = withContext(Dispatchers.IO) {
        val uri = Uri.parse(source)
        val original = decode(uri)
        val square = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        var output: File? = null
        try {
            val side = minOf(original.width, original.height)
            val left = (original.width - side) / 2
            val top = (original.height - side) / 2
            Canvas(square).apply {
                drawColor(Color.WHITE)
                drawBitmap(original, Rect(left, top, left + side, top + side),
                    Rect(0, 0, 512, 512), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            }
            val folder = File(root, hash(userId))
            check(folder.isDirectory || folder.mkdirs()) { "Không tạo được thư mục ảnh đại diện." }
            output = File(folder, "${UUID.randomUUID()}.jpg")
            output.outputStream().use {
                check(square.compress(Bitmap.CompressFormat.JPEG, 88, it)) { "Không ghi được ảnh đại diện." }
            }
            output.absolutePath
        } catch (error: Exception) {
            output?.delete()
            throw error
        } finally {
            original.recycle()
            square.recycle()
        }
    }

    suspend fun readAvatar(path: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = ownedFile(path) ?: File(path).canonicalFile.takeIf {
            it.isFile && it.path.startsWith(File(app.filesDir, "diary_media").canonicalPath + File.separator)
        } ?: return@withContext null
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = 2 })
    }

    suspend fun deleteDraft(path: String?, userId: String) = withContext(Dispatchers.IO) {
        try {
            if (path != null) {
                val file = ownedFile(path)
                if (file?.parentFile?.name == hash(userId)) file.delete()
            }
        } catch (_: IOException) { /* Không làm lỗi thao tác lưu khi dọn ảnh cũ. */ }
        catch (_: SecurityException) { }
    }

    suspend fun deleteCameraSource(source: String) = withContext(Dispatchers.IO) {
        val uri = Uri.parse(source)
        if (uri.scheme == "content" && uri.authority == "${app.packageName}.momentphotos") {
            runCatching { app.contentResolver.delete(uri, null, null) }
        }
        Unit
    }

    private fun ownedFile(path: String): File? {
        val file = File(path).canonicalFile
        val prefix = root.canonicalPath + File.separator
        return file.takeIf { it.path.startsWith(prefix) && it.isFile }
    }

    private fun decode(uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = minOf(1f, 1024f / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1))
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Ảnh không đọc được.")
        var sample = 1
        while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
        val bitmap = app.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IOException("Không đọc được nội dung ảnh.")
        val orientation = runCatching {
            app.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
        }
        if (matrix.isIdentity) return bitmap
        val corrected = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (corrected !== bitmap) bitmap.recycle()
        return corrected
    }

    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}

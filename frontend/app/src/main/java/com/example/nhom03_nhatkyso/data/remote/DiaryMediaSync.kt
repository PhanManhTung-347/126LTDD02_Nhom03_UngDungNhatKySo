package com.example.nhom03_nhatkyso.data.remote

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class DiaryMediaSync(
    context: Context,
    private val sessions: BackendSessionManager
) {
    private val app = context.applicationContext

    suspend fun upload(ownerId: String, source: String, refresh: Boolean = false): String {
        val uri = Uri.parse(source)

        val cachedId = withContext(Dispatchers.IO) {
            cachedMediaId(ownerId, uri)
        }
        if (cachedId != null && !refresh) return cachedId

        val bytes = withContext(Dispatchers.IO) {
            requireNotNull(app.contentResolver.openInputStream(uri)) {
                "Không đọc được ảnh nhật ký. Hãy chọn lại ảnh."
            }.use { it.readBoundedMedia() }
        }

        val idBytes = "$ownerId:".toByteArray(Charsets.UTF_8) + bytes
        val mediaId = cachedId ?: UUID.nameUUIDFromBytes(idBytes).toString()
        sessions.uploadMedia(ownerId, mediaId, bytes)

        return mediaId
    }

    suspend fun download(ownerId: String, mediaId: String): String {
        val id = UUID.fromString(mediaId).toString()
        val directory = mediaDirectory(ownerId)
        val file = File(directory, id)

        val exists = withContext(Dispatchers.IO) {
            file.isFile && file.length() > 0
        }

        if (!exists) {
            val bytes = sessions.downloadMedia(ownerId, id)

            withContext(Dispatchers.IO) {
                check(directory.isDirectory || directory.mkdirs()) {
                    "Không tạo được thư mục ảnh của tài khoản."
                }

                val target = AtomicFile(file)
                val stream = target.startWrite()
                try {
                    stream.write(bytes)
                    target.finishWrite(stream)
                } catch (error: Exception) {
                    target.failWrite(stream)
                    throw error
                }
            }
        }

        return Uri.fromFile(file).toString()
    }

    private fun mediaDirectory(ownerId: String): File =
        File(app.filesDir, "diary_media/${UUID.fromString(ownerId)}")

    private fun cachedMediaId(ownerId: String, uri: Uri): String? {
        if (uri.scheme != "file") return null

        val path = uri.path ?: return null
        val file = File(path).canonicalFile
        val directory = mediaDirectory(ownerId).canonicalFile

        if (file.parentFile != directory || !file.isFile || file.length() == 0L) {
            return null
        }

        return runCatching { UUID.fromString(file.name).toString() }.getOrNull()
    }
}

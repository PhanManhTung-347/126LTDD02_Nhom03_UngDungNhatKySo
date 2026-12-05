package com.example.nhom03_nhatkyso.data.local.backup

import com.example.nhom03_nhatkyso.core.validation.BackupValidation
import com.example.nhom03_nhatkyso.AppContainer

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class SettingsBackupManager(
    context: Context,
    private val container: AppContainer
) {
    private val app = context.applicationContext
    private val mediaRoots = listOf("moments", "profile_avatars")
    private val roots = BackupCodec.dataNames + mediaRoots

    suspend fun exportTo(uri: Uri): Int = withContext(Dispatchers.IO) {
        val data = container.personalStore.snapshot()
        require(data.activity.activities.none { !it.isDeleted && it.endedAt == null }) {
            "Hãy lưu hoặc hủy hoạt động trước khi sao lưu."
        }
        val entries = BackupCodec.encode(data)
        val output = app.contentResolver.openOutputStream(uri, "w")
            ?: error("Không mở được vị trí lưu file.")
        var count = 0
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            val manifest = JSONObject().apply {
                put("format", FORMAT)
                put("package", app.packageName)
                put("createdAt", System.currentTimeMillis())
                put("roots", JSONArray(roots))
            }
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            entries.forEach { (name, json) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(json.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                count++
            }
            mediaRoots.forEach { root ->
                val source = File(app.filesDir, root)
                if (!source.exists()) return@forEach
                val files = if (source.isFile) listOf(source) else
                    source.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }.toList()
                files.forEach { file ->
                    val name = file.relativeTo(app.filesDir).invariantSeparatorsPath
                    require(isAllowed(name)) { "Đường dẫn dữ liệu không hợp lệ." }
                    zip.putNextEntry(ZipEntry(name))
                    FileInputStream(file).use { it.copyTo(zip) }
                    zip.closeEntry()
                    count++
                }
            }
        }
        count
    }

    suspend fun restoreFrom(uri: Uri): Int = withContext(Dispatchers.IO) {
        val staging = File(app.cacheDir, "nks-restore-${UUID.randomUUID()}").apply { mkdirs() }
        val rollback = File(app.cacheDir, "nks-rollback-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val input = app.contentResolver.openInputStream(uri)
                ?: error("Không đọc được file đã chọn.")
            var expanded = 0L
            var count = 0
            var manifest: JSONObject? = null
            val seenEntries = mutableSetOf<String>()
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) { zip.closeEntry(); continue }
                    count++
                    require(count <= MAX_ENTRIES) { "File có quá nhiều thành phần." }
                    val name = entry.name
                    require(name == MANIFEST || isAllowed(name)) { "File có đường dẫn không được hỗ trợ." }
                    require(seenEntries.add(name)) { "File chứa mục dữ liệu bị lặp." }
                    val target = File(staging, name).canonicalFile
                    require(target.path.startsWith(staging.canonicalPath + File.separator)) {
                        "File chứa đường dẫn không an toàn."
                    }
                    target.parentFile?.mkdirs()
                    if (name == MANIFEST) {
                        manifest = JSONObject(String(readBounded(zip, 64 * 1024), Charsets.UTF_8))
                    } else {
                        FileOutputStream(target).use { out ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val n = zip.read(buffer)
                                if (n < 0) break
                                expanded += n
                                require(expanded <= MAX_BYTES) { "Bản sao lưu vượt 512 MB." }
                                out.write(buffer, 0, n)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            val info = requireNotNull(manifest) { "Không tìm thấy manifest Nhật Ký Số." }
            require(info.optInt("format") == FORMAT && info.optString("package") == app.packageName) {
                "File sai phiên bản hoặc không thuộc ứng dụng này."
            }
            val archivedRoots = info.optJSONArray("roots") ?: error("Manifest thiếu danh sách dữ liệu.")
            require(archivedRoots.length() == roots.size && roots.all { expected ->
                (0 until archivedRoots.length()).any { archivedRoots.optString(it) == expected }
            }) { "Bản sao lưu thiếu nhóm dữ liệu cần thiết." }
            require(roots.any { File(staging, it).exists() }) { "Không có dữ liệu để khôi phục." }

            BackupValidation.validate(staging)
            val imported = BackupCodec.read(staging)
            withContext(NonCancellable) {
                mediaRoots.forEach { root ->
                    val current = File(app.filesDir, root)
                    if (current.exists()) check(current.copyRecursively(File(rollback, root), overwrite = true))
                }
                val replaced = mutableListOf<String>()
                try {
                    mediaRoots.forEach { root ->
                        val current = File(app.filesDir, root)
                        val saved = File(staging, root)
                        replaced += root
                        check(current.deleteRecursively()) { "Không thể thay thế thư mục ảnh $root." }
                        if (saved.exists()) check(saved.copyRecursively(current, overwrite = true))
                    }
                    container.restorePersonalData(imported)
                } catch (failure: Exception) {
                    replaced.asReversed().forEach { root ->
                        val current = File(app.filesDir, root)
                        current.deleteRecursively()
                        val old = File(rollback, root)
                        if (old.exists()) old.copyRecursively(current, overwrite = true)
                    }
                    throw failure
                }
            }
            count
        } finally {
            staging.deleteRecursively()
            rollback.deleteRecursively()
        }
    }

    private fun isAllowed(path: String): Boolean {
        if (path.startsWith("/") || path.contains('\\') ||
            path.split('/').any { it == ".." || it == "." }) return false
        return path in BackupCodec.dataNames || mediaRoots.any { path.startsWith("$it/") }
    }

    private fun readBounded(input: ZipInputStream, limit: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            require(output.size() + n <= limit) { "Manifest quá lớn." }
            output.write(buffer, 0, n)
        }
        return output.toByteArray()
    }

    companion object {
        private const val FORMAT = 1
        private const val MANIFEST = "nks-manifest.json"
        private const val MAX_ENTRIES = 5000
        private const val MAX_BYTES = 512L * 1024 * 1024
    }
}
package com.example.nhom03_nhatkyso.feature.admin

import com.example.nhom03_nhatkyso.core.validation.NksValidation

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.util.UUID

class LocalAdminRepository(context: Context) : AdminRepository {
    private val file = AtomicFile(File(context.noBackupFilesDir, "admin_demo_v16.json"))
    private val mutex = Mutex()
    private var cache: AdminSnapshot? = null

    override suspend fun load(): AdminSnapshot = withContext(Dispatchers.IO) {
        mutex.withLock { readLocked() }
    }
    private fun readLocked(): AdminSnapshot {
        cache?.let { return it }
        val raw = try {
            file.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: FileNotFoundException) {
            val initial = seed(); write(initial); cache = initial; return initial
        }
        // Không tự ghi đè khi JSON bị hỏng: UI cho phép thử lại/reset có xác nhận.
        return decode(JSONObject(raw)).also { cache = it }
    }
    private suspend fun change(block: (AdminSnapshot) -> AdminSnapshot): AdminSnapshot =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val next = block(readLocked())
                write(next); cache = next; next
            }
        }
    private fun log(s: AdminSnapshot, action: String, target: String, detail: String) =
        s.copy(audits = (listOf(AdminAudit(UUID.randomUUID().toString(),
            System.currentTimeMillis(), action, target, detail)) + s.audits).take(1000))

    override suspend fun setLocked(userId: String, locked: Boolean, reason: String) = change { s ->
        val u = s.users.firstOrNull { it.id == userId } ?: error("Tài khoản không tồn tại.")
        require(u.locked != locked) { "Trạng thái tài khoản đã thay đổi. Hãy tải lại." }
        if (locked) NksValidation.requireValid(NksValidation.lockReason(reason))
        val next = s.copy(users = s.users.map {
            if (it.id == userId) it.copy(locked = locked, lockReason = if (locked) reason.trim() else "") else it
        })
        log(next, if (locked) "Khóa tài khoản" else "Mở khóa tài khoản", userId, reason.trim())
    }
    override suspend fun unlinkDevice(deviceId: String, requestCode: String) = change { s ->
        NksValidation.requireValid(NksValidation.requestCode(requestCode))
        val d = s.devices.firstOrNull { it.id == deviceId } ?: error("Thiết bị đã được gỡ.")
        log(s.copy(devices = s.devices.filterNot { it.id == deviceId }),
            "Gỡ liên kết thiết bị", d.userId, "${d.model} · ${requestCode.trim()}")
    }
    override suspend fun retryBackup(backupId: String) = change { s ->
        val b = s.backups.firstOrNull { it.id == backupId } ?: error("Không tìm thấy bản sao lưu.")
        require(b.status == BackupStatus.FAILED) { "Bản sao lưu này không cần thử lại." }
        require(b.attempts < 3) { "Đã đủ 3 lần thử lại. Cần hỗ trợ từ backend sau này." }
        val u = s.users.first { it.id == b.userId }
        require(!u.locked) { "Hãy mở khóa tài khoản trước khi thử lại." }
        // Chỉ mô phỏng kết quả. Không tải file, không gọi cloud ở bước 16.
        val valid = s.backups.filter { it.userId == b.userId && it.status == BackupStatus.VALID }
            .sortedByDescending { it.createdAt }
        val keep = valid.take(s.config.maxVersions - 1)
        val fits = keep.sumOf { it.sizeMb.toLong() } + b.sizeMb <= s.config.quotaMb.toLong()
        if (!fits) {
            val failed = b.copy(attempts = b.attempts + 1, error = "Vượt hạn mức lưu trữ cấu hình.")
            log(s.copy(backups = s.backups.map { if (it.id == b.id) failed else it }),
                "Thử lại thất bại", b.id, "DEMO · vượt dung lượng · lần ${failed.attempts}/3")
        } else {
            val newestTime = maxOf(System.currentTimeMillis(), (valid.firstOrNull()?.createdAt ?: 0L) + 1)
            val done = b.copy(status = BackupStatus.VALID, attempts = b.attempts + 1,
                createdAt = newestTime, error = "")
            val oldIds = valid.drop(s.config.maxVersions - 1).map { it.id }.toSet()
            val next = s.copy(backups = s.backups.filterNot { it.id in oldIds }.map {
                if (it.id == b.id) done else it
            })
            log(next, "Thử lại thành công", b.id,
                "DEMO · ${b.sizeMb} MB · dọn ${oldIds.size} phiên bản cũ sau khi có bản hợp lệ mới")
        }
    }
    override suspend fun deleteBackup(backupId: String) = change { s ->
        val b = s.backups.firstOrNull { it.id == backupId } ?: error("Bản sao lưu không tồn tại.")
        require(AdminRules.canDelete(s, b)) { "Chỉ được xóa phiên bản hợp lệ cũ; luôn giữ bản mới nhất." }
        log(s.copy(backups = s.backups.filterNot { it.id == b.id }), "Xóa bản sao lưu cũ", b.id,
            "${b.userId} · ${b.sizeMb} MB")
    }
    override suspend fun saveConfig(config: AdminConfig) = change { s ->
        AdminRules.validateConfig(config)
        log(s.copy(config = config), "Đổi cấu hình", "Hệ thống",
            "${config.quotaMb} MB/tài khoản · ${config.maxVersions} phiên bản · cảnh báo ${config.warningPercent}%")
    }
    override suspend fun record(action: String, detail: String) = change { log(it, action, "Admin demo", detail) }
    override suspend fun resetDemo(): AdminSnapshot = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = seed(); write(next); cache = next; next
        }
    }
    private fun seed(): AdminSnapshot {
        val now = System.currentTimeMillis()
        val names = listOf("Nguyễn Minh Anh", "Trần Hoài Nam", "Lê Thanh Hà", "Phạm Ngọc Linh", "Võ Gia Huy", "Đặng Bảo An")
        val users = names.mapIndexed { i, n -> AdminUser("U${1001 + i}", n, "demo${i + 1}@example.com",
            AdminDates.daysAgo(40 - i * 7, now), AdminDates.daysAgo(i % 3, now), i == 5,
            if (i == 5) "Khóa mẫu để trình diễn chức năng mở khóa." else "") }
        val devices = users.take(5).mapIndexed { i, u -> AdminDevice("D$i", u.id,
            listOf("Samsung Galaxy A55", "Pixel 8", "OPPO Reno 12", "Xiaomi 14", "Galaxy S24")[i], u.joinedAt) }
        val backups = users.take(5).flatMapIndexed { i, u ->
            listOf(AdminBackup("BK${i}A", u.id, AdminDates.daysAgo(4 + i, now), 60 + i * 12, BackupStatus.VALID),
                AdminBackup("BK${i}B", u.id, AdminDates.daysAgo(i % 2, now), 90 + i * 12, BackupStatus.VALID))
        } + users.take(2).mapIndexed { i, u -> AdminBackup("ERR$i", u.id, now - i * 60000L,
            100 + i * 20, BackupStatus.FAILED, error = "Kết nối bị gián đoạn (dữ liệu mẫu).") }
        val visits = (0..29).flatMap { day -> users.filterIndexed { i, u ->
            (day + i) % 3 != 0 && u.joinedAt <= AdminDates.daysAgo(day, now)
        }.map { AdminVisit(it.id, AdminDates.daysAgo(day, now)) } }
        return AdminSnapshot(users, devices, backups, listOf(AdminAudit("seed", now,
            "Khởi tạo demo", "Bước 16", "Bộ dữ liệu giả lập độc lập với tài khoản người dùng.")), visits, AdminConfig())
    }
    private fun write(s: AdminSnapshot) {
        var stream: FileOutputStream? = null
        try {
            stream = file.startWrite()
            stream.write(encode(s).toString().toByteArray(Charsets.UTF_8)); file.finishWrite(stream)
        } catch (e: Exception) {
            stream?.let { file.failWrite(it) }; throw e
        }
    }
    private fun <T> array(items: List<T>, block: (T) -> JSONObject) = JSONArray().apply { items.forEach { put(block(it)) } }
    private fun encode(s: AdminSnapshot) = JSONObject().apply {
        put("schema", 1)
        put("users", array(s.users) { u -> JSONObject().apply {
            put("id", u.id); put("name", u.name); put("email", u.email); put("joined", u.joinedAt)
            put("seen", u.lastSeen); put("locked", u.locked); put("reason", u.lockReason)
        } })
        put("devices", array(s.devices) { d -> JSONObject().apply {
            put("id", d.id); put("user", d.userId); put("model", d.model); put("linked", d.linkedAt)
        } })
        put("backups", array(s.backups) { b -> JSONObject().apply {
            put("id", b.id); put("user", b.userId); put("at", b.createdAt); put("mb", b.sizeMb)
            put("status", b.status.name); put("attempts", b.attempts); put("error", b.error)
        } })
        put("audits", array(s.audits) { a -> JSONObject().apply {
            put("id", a.id); put("at", a.at); put("action", a.action); put("target", a.target)
            put("detail", a.detail); put("actor", a.actor)
        } })
        put("visits", array(s.visits) { v -> JSONObject().apply { put("user", v.userId); put("at", v.at) } })
        put("config", JSONObject().apply {
            put("quota", s.config.quotaMb); put("versions", s.config.maxVersions); put("warning", s.config.warningPercent)
        })
    }
    private fun <T> JSONArray.read(block: (JSONObject) -> T): List<T> = List(length()) { block(getJSONObject(it)) }
    private fun decode(j: JSONObject): AdminSnapshot {
        require(j.getInt("schema") == 1) { "Phiên bản dữ liệu admin chưa được hỗ trợ." }
        val c = j.getJSONObject("config")
        return AdminSnapshot(
            j.getJSONArray("users").read { AdminUser(it.getString("id"), it.getString("name"), it.getString("email"),
                it.getLong("joined"), it.getLong("seen"), it.getBoolean("locked"), it.getString("reason")) },
            j.getJSONArray("devices").read { AdminDevice(it.getString("id"), it.getString("user"), it.getString("model"), it.getLong("linked")) },
            j.getJSONArray("backups").read { AdminBackup(it.getString("id"), it.getString("user"), it.getLong("at"),
                it.getInt("mb"), BackupStatus.valueOf(it.getString("status")), it.getInt("attempts"), it.getString("error")) },
            j.getJSONArray("audits").read { AdminAudit(it.getString("id"), it.getLong("at"), it.getString("action"),
                it.getString("target"), it.getString("detail"), it.getString("actor")) },
            j.getJSONArray("visits").read { AdminVisit(it.getString("user"), it.getLong("at")) },
            AdminConfig(c.getInt("quota"), c.getInt("versions"), c.getInt("warning"))
        )
    }
}
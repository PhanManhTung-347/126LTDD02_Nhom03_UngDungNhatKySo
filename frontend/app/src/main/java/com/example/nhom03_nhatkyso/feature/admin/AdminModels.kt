package com.example.nhom03_nhatkyso.feature.admin

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class AdminUser(
    val id: String, val name: String, val email: String,
    val joinedAt: Long, val lastSeen: Long, val locked: Boolean = false,
    val lockReason: String = ""
)
data class AdminDevice(val id: String, val userId: String, val model: String, val linkedAt: Long)
enum class BackupStatus { VALID, FAILED }
data class AdminBackup(
    val id: String, val userId: String, val createdAt: Long,
    val sizeMb: Int, val status: BackupStatus, val attempts: Int = 0,
    val error: String = ""
)
data class AdminAudit(
    val id: String, val at: Long, val action: String, val target: String,
    val detail: String, val actor: String = "admin.demo@nhatkyso.vn"
)
data class AdminConfig(val quotaMb: Int = 1024, val maxVersions: Int = 3, val warningPercent: Int = 80)
data class AdminVisit(val userId: String, val at: Long)
data class AdminSnapshot(
    val users: List<AdminUser>, val devices: List<AdminDevice>,
    val backups: List<AdminBackup>, val audits: List<AdminAudit>,
    val visits: List<AdminVisit>, val config: AdminConfig
)

object AdminDates {
    fun format(at: Long, pattern: String = "dd/MM/yyyy · HH:mm"): String =
        SimpleDateFormat(pattern, Locale.forLanguageTag("vi-VN")).format(at)
    fun startOfDay(at: Long = System.currentTimeMillis()): Long =
        Calendar.getInstance().apply {
            timeInMillis = at
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    fun daysAgo(days: Int, now: Long = System.currentTimeMillis()): Long =
        Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, -days) }.timeInMillis
}

object AdminRules {
    fun canDelete(s: AdminSnapshot, b: AdminBackup): Boolean =
        b.status == BackupStatus.VALID && s.backups.any {
            it.userId == b.userId && it.status == BackupStatus.VALID && it.createdAt > b.createdAt
        }
    fun usedMb(s: AdminSnapshot, userId: String? = null): Long = s.backups.filter {
        it.status == BackupStatus.VALID && (userId == null || it.userId == userId)
    }.sumOf { it.sizeMb.toLong() }
    fun validateConfig(c: AdminConfig) {
        require(c.quotaMb in 256..102400) { "Dung lượng mỗi tài khoản phải từ 256 đến 102400 MB." }
        require(c.maxVersions in 2..10) { "Số phiên bản phải từ 2 đến 10." }
        require(c.warningPercent in 50..95) { "Ngưỡng cảnh báo phải từ 50 đến 95%." }
    }
}

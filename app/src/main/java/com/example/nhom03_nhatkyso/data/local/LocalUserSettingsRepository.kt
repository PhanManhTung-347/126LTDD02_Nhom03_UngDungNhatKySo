package com.example.nhom03_nhatkyso.data.local

import android.content.Context
import com.example.nhom03_nhatkyso.domain.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

/** Tùy chọn riêng của từng tài khoản trên thiết bị, không phải kho lưu phiên đăng nhập. */
class LocalUserSettingsRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nks_settings_v12", Context.MODE_PRIVATE)

    fun get(userId: String): UserSettings = synchronized(lock) {
        val p = prefix(userId)
        UserSettings(
            reminderEnabled = prefs.getBoolean("$p.enabled", false),
            reminderHour = prefs.getInt("$p.hour", 21).coerceIn(0, 23),
            reminderMinute = prefs.getInt("$p.minute", 30).coerceIn(0, 59),
            gpsDefault = prefs.getBoolean("$p.gps", false),
            revision = prefs.getString("$p.revision", "").orEmpty()
        )
    }

    suspend fun update(userId: String, transform: (UserSettings) -> UserSettings): UserSettings =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                require(userId.isNotBlank()) { "Chưa xác định tài khoản lưu cài đặt." }
                val value = transform(get(userId)).copy(revision = UUID.randomUUID().toString())
                require(value.reminderHour in 0..23 && value.reminderMinute in 0..59) { "Giờ nhắc phải từ 00:00 đến 23:59." }
                val p = prefix(userId)
                check(prefs.edit().putBoolean("$p.enabled", value.reminderEnabled)
                    .putInt("$p.hour", value.reminderHour).putInt("$p.minute", value.reminderMinute)
                    .putBoolean("$p.gps", value.gpsDefault).putString("$p.revision", value.revision).commit()) {
                    "Chưa ghi được cài đặt xuống thiết bị. Vui lòng thử lại."
                }
                value
            }
        }

    // Chỉ dùng để chọn lời nhắc; tuyệt đối không khôi phục đăng nhập từ giá trị này.
    fun activeReminderUser(): String? = prefs.getString("active_reminder_user", null)
    fun setActiveReminderUser(userId: String?) {
        prefs.edit().putString("active_reminder_user", userId).apply()
    }
    fun sentDay(userId: String): String? = prefs.getString("${prefix(userId)}.sent_day", null)
    fun markSent(userId: String, day: String) {
        prefs.edit().putString("${prefix(userId)}.sent_day", day).apply()
    }
    fun nextReminderAt(): Long = prefs.getLong("next_reminder_at", 0L)
    fun schedulerError(): String? = prefs.getString("scheduler_error", null)
    fun recordSchedule(at: Long, error: String? = null) {
        prefs.edit().putLong("next_reminder_at", at).putString("scheduler_error", error).apply()
    }

    private fun prefix(userId: String): String = MessageDigest.getInstance("SHA-256")
        .digest(userId.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }

    companion object { private val lock = Any() }
}
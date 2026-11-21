package com.example.nhom03_nhatkyso.core.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.nhom03_nhatkyso.data.local.LocalUserSettingsRepository

class DiaryReminderScheduler(context: Context, private val settings: LocalUserSettingsRepository) {
    private val context = context.applicationContext
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun selectAccount(userId: String?) {
        settings.setActiveReminderUser(userId)
        DiaryNotifications.cancel(context)
        refresh()
    }

    /** Một alarm duy nhất cho tài khoản hiện tại. Không xin quyền báo thức chính xác. */
    fun refresh() {
        val base = Intent(context, DiaryReminderReceiver::class.java).setAction(ACTION_REMIND)
        PendingIntent.getBroadcast(context, REQUEST_CODE, base,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
            alarms.cancel(it)
            it.cancel()
        }
        settings.recordSchedule(0)
        val userId = settings.activeReminderUser() ?: return
        val value = settings.get(userId)
        DiaryNotifications.createChannel(context)
        if (!value.reminderEnabled || !DiaryNotifications.allowed(context)) return
        val next = ReminderTime.next(value.reminderHour, value.reminderMinute)
        val intent = base.putExtra("userId", userId).putExtra("revision", value.revision)
            .putExtra("scheduledAt", next)
        val pending = PendingIntent.getBroadcast(context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            settings.recordSchedule(next)
        } catch (error: RuntimeException) {
            pending.cancel()
            settings.recordSchedule(0, error.message ?: "Không đặt được lịch nhắc.")
        }
    }

    fun handleAlarm(intent: Intent) {
        val userId = settings.activeReminderUser() ?: return
        val value = settings.get(userId)
        if (!value.reminderEnabled || intent.getStringExtra("userId") != userId) return
        if (intent.getStringExtra("revision") != value.revision) {
            // Cài đặt đã lưu nhưng tiến trình có thể bị dừng trước lúc đặt lại alarm.
            refresh()
            return
        }
        val scheduled = intent.getLongExtra("scheduledAt", 0)
        val now = System.currentTimeMillis()
        // Tự đặt lần tiếp theo trước khi gửi thông báo; không dùng khoảng lặp 24h (múi giờ/DST).
        refresh()
        val day = ReminderTime.day(now)
        if (scheduled <= 0 || now < scheduled || now - scheduled > 6 * 60 * 60 * 1000L ||
            ReminderTime.day(scheduled) != day || settings.sentDay(userId) == day) return
        if (DiaryNotifications.show(context)) settings.markSent(userId, day)
    }

    companion object {
        const val ACTION_REMIND = "com.example.nhom03_nhatkyso.DIARY_REMINDER"
        private const val REQUEST_CODE = 1201
    }
}
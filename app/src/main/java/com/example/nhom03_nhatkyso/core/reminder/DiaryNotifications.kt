package com.example.nhom03_nhatkyso.core.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.nhom03_nhatkyso.MainActivity
import com.example.nhom03_nhatkyso.R

object DiaryNotifications {
    const val CHANNEL_ID = "nks_diary_reminders_v1"
    private const val REMINDER_ID = 12001
    private const val PREVIEW_ID = 12002

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Nhắc viết nhật ký", NotificationManager.IMPORTANCE_DEFAULT)
            channel.description = "Lời nhắc mỗi ngày theo giờ bạn lựa chọn"
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    fun allowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL_ID)
            if (channel?.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    /** Không đưa tên, vị trí, ảnh hay nội dung nhật ký lên màn hình khóa. */
    fun show(context: Context, preview: Boolean = false): Boolean {
        createChannel(context)
        if (!allowed(context)) return false
        val open = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(context, 1200, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nks_reminder_notification)
            .setContentTitle(if (preview) "Thử lời nhắc · Nhật ký số" else "Hôm nay của bạn thế nào?")
            .setContentText("Dành một phút lưu lại điều đáng nhớ nhé.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Dành một phút lưu lại điều đáng nhớ nhé. Chạm để mở Nhật ký số."))
            .setContentIntent(pending).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT).build()
        return try {
            NotificationManagerCompat.from(context).notify(if (preview) PREVIEW_ID else REMINDER_ID, notification)
            true
        } catch (_: SecurityException) { false }
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(REMINDER_ID)
        NotificationManagerCompat.from(context).cancel(PREVIEW_ID)
    }
}
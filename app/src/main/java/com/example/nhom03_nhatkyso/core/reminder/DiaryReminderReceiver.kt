package com.example.nhom03_nhatkyso.core.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.nhom03_nhatkyso.NhatKySoApplication

class DiaryReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduler = (context.applicationContext as NhatKySoApplication).reminderScheduler
        when (intent.action) {
            DiaryReminderScheduler.ACTION_REMIND -> scheduler.handleAlarm(intent)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED -> scheduler.refresh()
        }
    }
}
package com.example.nhom03_nhatkyso.core.reminder

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object ReminderTime {
    fun display(hour: Int, minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", hour, minute)

    fun next(hour: Int, minute: Int, now: Long = System.currentTimeMillis(),
             zone: TimeZone = TimeZone.getDefault()): Long {
        require(hour in 0..23 && minute in 0..59)
        return Calendar.getInstance(zone).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) {
                add(Calendar.DAY_OF_YEAR, 1)
                // Đặt lại giờ mong muốn sau khi Calendar chuẩn hóa giờ bị thiếu ở ngày đổi DST.
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
            }
        }.timeInMillis
    }

    fun day(at: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(at))
}
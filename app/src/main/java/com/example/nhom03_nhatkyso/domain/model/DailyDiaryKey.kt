package com.example.nhom03_nhatkyso.domain.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object DailyDiaryKey {

    fun dateKey(timestamp: Long): String {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = timestamp
        }

        return String.format(
            Locale.ROOT,
            "%04d-%02d-%02d",
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun diaryId(userId: String, timestamp: Long): String {
        return "diary-$userId-${dateKey(timestamp)}"
    }

    fun startOfDay(timestamp: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timestamp
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun sameDay(first: Long, second: Long): Boolean {
        return dateKey(first) == dateKey(second)
    }

    fun displayDate(timestamp: Long): String {
        return SimpleDateFormat(
            "dd/MM/yyyy",
            Locale.forLanguageTag("vi-VN")
        ).format(timestamp)
    }
}
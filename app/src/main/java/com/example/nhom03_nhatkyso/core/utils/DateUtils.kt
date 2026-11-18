package com.example.nhom03_nhatkyso.core.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object DateUtils {
    val locale: Locale = Locale.forLanguageTag("vi-VN")
    fun demoDate(): Long = Calendar.getInstance().apply {
        clear(); set(2026, Calendar.SEPTEMBER, 24, 12, 0, 0)
    }.timeInMillis
    fun format(time: Long, pattern: String): String =
        SimpleDateFormat(pattern, locale).format(time).replaceFirstChar { it.titlecase(locale) }
    fun sameDay(a: Long, b: Long): Boolean {
        val x = Calendar.getInstance().apply { timeInMillis = a }
        val y = Calendar.getInstance().apply { timeInMillis = b }
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) &&
            x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }
    fun dateWithCurrentTime(
        selectedDate: Long,
        now: Long = System.currentTimeMillis()
    ): Long {
        val selected = Calendar.getInstance().apply {
            timeInMillis = selectedDate
        }
        val current = Calendar.getInstance().apply {
            timeInMillis = now
        }

        selected.set(Calendar.HOUR_OF_DAY, current.get(Calendar.HOUR_OF_DAY))
        selected.set(Calendar.MINUTE, current.get(Calendar.MINUTE))
        selected.set(Calendar.SECOND, current.get(Calendar.SECOND))
        selected.set(Calendar.MILLISECOND, current.get(Calendar.MILLISECOND))

        return selected.timeInMillis
    }
}

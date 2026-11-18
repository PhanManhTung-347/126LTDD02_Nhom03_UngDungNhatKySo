package com.example.nhom03_nhatkyso.domain.model

data class UserSettings(
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 21,
    val reminderMinute: Int = 30,
    val gpsDefault: Boolean = false,
    val revision: String = ""
)
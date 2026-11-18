package com.example.nhom03_nhatkyso.domain.model

data class ActivityEntry(
    val id: String,
    val userId: String,
    val title: String,
    val category: String,
    val note: String = "",
    val startedAt: Long,
    val endedAt: Long? = null,
    val durationMillis: Long = 0L,
    val elapsedBeforePauseMillis: Long = 0L,
    val resumedAtElapsedRealtime: Long = 0L,
    val isPaused: Boolean = false,
    val isDeleted: Boolean = false,
    val diaryId: String? = null,
    val gpsEnabled: Boolean = false,
    val categoryId: String? = null
)
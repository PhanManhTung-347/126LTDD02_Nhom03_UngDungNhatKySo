package com.example.nhom03_nhatkyso.domain.model

data class MomentEntry(
    val id: String,
    val userId: String,
    val diaryId: String,
    val title: String,
    val note: String = "",
    val photoUri: String,
    val createdAt: Long,
    val isDeleted: Boolean = false,
    val mood: String = "Bình yên",
    val isFavorite: Boolean = false,
    val place: String = "",
    val activityId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null
)
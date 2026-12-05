package com.example.nhom03_nhatkyso.domain.model

data class ActivityLocationPoint(
    val activityId: String,
    val userId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val recordedAt: Long
)
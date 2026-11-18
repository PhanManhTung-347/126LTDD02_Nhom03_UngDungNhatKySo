package com.example.nhom03_nhatkyso.domain.model

data class UserProfile(
    val userId: String,
    val fullName: String,
    val displayName: String,
    val bio: String = "",
    val avatarPath: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)
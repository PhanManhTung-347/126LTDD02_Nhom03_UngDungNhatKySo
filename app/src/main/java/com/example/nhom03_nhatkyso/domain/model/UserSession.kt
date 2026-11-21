package com.example.nhom03_nhatkyso.domain.model

enum class UserRole { USER, ADMIN }

data class UserSession(
    val id: String,
    val displayName: String,
    val email: String,
    val role: UserRole = UserRole.USER,
    val isLocal: Boolean = false
)
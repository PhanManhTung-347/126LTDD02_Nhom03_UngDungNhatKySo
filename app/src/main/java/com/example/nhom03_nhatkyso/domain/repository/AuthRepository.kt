package com.example.nhom03_nhatkyso.domain.repository

import com.example.nhom03_nhatkyso.domain.model.UserSession

interface AuthRepository {
    suspend fun login(email: String, password: String): UserSession
    suspend fun register(name: String, email: String, password: String)
    suspend fun requestPasswordReset(email: String)
}

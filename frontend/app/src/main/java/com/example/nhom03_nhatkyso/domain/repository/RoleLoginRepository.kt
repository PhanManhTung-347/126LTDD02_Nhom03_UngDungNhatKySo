package com.example.nhom03_nhatkyso.domain.repository

import com.example.nhom03_nhatkyso.domain.model.LoginDestination

interface RoleLoginRepository {
    suspend fun login(email: String, password: String): LoginDestination

    suspend fun loginWithGoogle(idToken: String): LoginDestination =
        error("Đăng nhập Google cần kết nối máy chủ.")
}

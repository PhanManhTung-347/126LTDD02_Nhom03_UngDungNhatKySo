package com.example.nhom03_nhatkyso.data.repository

import com.example.nhom03_nhatkyso.data.remote.BackendHttp
import com.example.nhom03_nhatkyso.data.remote.BackendSessionManager
import com.example.nhom03_nhatkyso.data.remote.json
import com.example.nhom03_nhatkyso.domain.model.LoginDestination
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.example.nhom03_nhatkyso.domain.repository.AuthRepository
import com.example.nhom03_nhatkyso.domain.repository.RoleLoginRepository

internal class RemoteAuthRepository(
    private val http: BackendHttp,
    private val sessions: BackendSessionManager
) : AuthRepository {

    override suspend fun login(email: String, password: String): UserSession =
        when (val result = sessions.begin(email, password)) {
            is LoginDestination.SignedIn -> result.session
            LoginDestination.AdminOtp ->
                error("Hãy xác thực mã trong luồng đăng nhập quản trị.")
        }

    override suspend fun register(name: String, email: String, password: String) {
        http.call(
            "POST",
            "/api/auth/register",
            json("name" to name, "email" to email, "password" to password)
        )
    }

    override suspend fun requestPasswordReset(email: String) {
        http.call(
            "POST",
            "/api/auth/forgot-password",
            json("email" to email)
        )
    }

    val roleLogin: RoleLoginRepository = object : RoleLoginRepository {
        override suspend fun login(email: String, password: String): LoginDestination =
            sessions.begin(email, password)

        override suspend fun loginWithGoogle(idToken: String): LoginDestination =
            sessions.beginGoogle(idToken)
    }

    suspend fun resendVerification(email: String) {
        http.call("POST", "/api/auth/resend-verification", json("email" to email))
    }

    suspend fun verifyEmail(email: String, code: String) {
        http.call(
            "POST",
            "/api/auth/verify-email",
            json("email" to email, "code" to code)
        )
    }

    suspend fun resetPassword(email: String, code: String, password: String) {
        http.call(
            "POST",
            "/api/auth/reset-password",
            json(
                "email" to email,
                "code" to code,
                "newPassword" to password
            )
        )
    }
}

package com.example.nhom03_nhatkyso.data.mock

import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.domain.model.LoginDestination
import com.example.nhom03_nhatkyso.domain.repository.RoleLoginRepository
import com.example.nhom03_nhatkyso.domain.repository.AuthRepository
import com.example.nhom03_nhatkyso.feature.admin.DemoAdminAuth

class DemoRoleLoginRepository(
    private val users: AuthRepository,
    private val admin: DemoAdminAuth,
    private val prepareDemo: suspend (com.example.nhom03_nhatkyso.domain.model.UserSession) -> Unit = {}
) : RoleLoginRepository {
    override suspend fun login(email: String, password: String): LoginDestination {
        val normalized = NksValidation.emailKey(email)
        admin.clearChallenge()
        return if (normalized == DemoAdminAuth.EMAIL) {
            admin.begin(normalized, password)
            LoginDestination.AdminOtp
        } else {
            val session = users.login(normalized, password)
            prepareDemo(session)
            LoginDestination.SignedIn(session)
        }
    }
}

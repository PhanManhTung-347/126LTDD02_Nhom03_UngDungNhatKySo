package com.example.nhom03_nhatkyso.data.remote

import com.example.nhom03_nhatkyso.data.local.auth.RefreshVault
import com.example.nhom03_nhatkyso.data.local.auth.SavedRefresh
import com.example.nhom03_nhatkyso.domain.model.LoginDestination
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.domain.model.UserSession
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class BackendSessionManager(
    private val http: BackendHttp,
    private val vault: RefreshVault,
    private val deviceName: String
) {
    private data class Session(
        val person: UserSession,
        val access: String,
        val refresh: String
    )

    private val gate = Mutex()
    private var active: Session? = null

    @Volatile
    private var adminChallenge: String? = null

    fun hasAdminChallenge(): Boolean = adminChallenge != null

    fun clearAdminChallenge() {
        adminChallenge = null
    }

    suspend fun begin(email: String, password: String): LoginDestination =
        gate.withLock {
            adminChallenge = null

            val reply = http.call(
                "POST",
                "/api/auth/login",
                json(
                    "email" to email,
                    "password" to password,
                    "deviceName" to deviceName
                )
            )
            val data = reply.json()

            if (reply.status == 202 && data.optString("next") == "ADMIN_OTP") {
                adminChallenge = data.getString("challengeId")
                LoginDestination.AdminOtp
            } else {
                check(reply.status == 200) { "Phản hồi đăng nhập không hợp lệ." }
                LoginDestination.SignedIn(accept(data).person)
            }
        }
    suspend fun beginGoogle(idToken: String): LoginDestination = gate.withLock {
        adminChallenge = null

        val data = http.call(
            "POST",
            "/api/auth/google",
            json("idToken" to idToken, "deviceName" to deviceName)
        ).json()

        LoginDestination.SignedIn(
            accept(data, expectedRole = UserRole.USER).person
        )
    }
    suspend fun verifyAdmin(code: String): UserSession = gate.withLock {
        val challenge = adminChallenge
            ?: error("Hãy đăng nhập lại để nhận mã xác thực.")

        val data = http.call(
            "POST",
            "/api/auth/admin-otp",
            json(
                "challengeId" to challenge,
                "code" to code,
                "deviceName" to deviceName
            )
        ).json()

        val session = accept(data, expectedRole = UserRole.ADMIN)
        adminChallenge = null
        session.person
    }

    suspend fun restore(): UserSession? = gate.withLock {
        active?.person ?: withContext(Dispatchers.IO) {
            vault.read()
        }?.let { saved ->
            refreshLocked(saved)?.person
        }
    }

    suspend fun logout() = gate.withLock {
        val refresh = active?.refresh
            ?: withContext(Dispatchers.IO) { vault.read() }?.token

        active = null
        adminChallenge = null
        withContext(Dispatchers.IO) { vault.clear() }

        if (refresh != null) {
            http.call(
                "POST",
                "/api/auth/logout",
                json("refreshToken" to refresh)
            )
        }
        Unit
    }

    suspend fun signed(
        owner: String,
        method: String,
        path: String,
        body: JSONObject? = null
    ): ApiReply = withAccess(owner) { token ->
        http.call(method, path, body, token)
    }

    suspend fun uploadMedia(owner: String, mediaId: String, photo: ByteArray) {
        val expectedId = UUID.fromString(mediaId).toString()
        val response = withAccess(owner) { token ->
            http.media(token, expectedId, photo)
        }

        val actualId = JSONObject(String(response, Charsets.UTF_8))
            .getString("mediaId")

        check(actualId == expectedId) {
            "Server trả về mã ảnh khác với yêu cầu."
        }
    }

    suspend fun downloadMedia(owner: String, mediaId: String): ByteArray =
        withAccess(owner) { token ->
            http.media(token, mediaId)
        }

    private suspend fun <T> withAccess(
        owner: String,
        request: suspend (String) -> T
    ): T {
        val initial = gate.withLock {
            active?.takeIf { it.person.id == owner }
        } ?: error("Phiên đăng nhập đã thay đổi.")

        val result = try {
            request(initial.access)
        } catch (error: ApiFailure) {
            if (error.status != 401) throw error

            val refreshed = gate.withLock {
                val current = active?.takeIf { it.person.id == owner }
                    ?: error("Phiên đăng nhập đã thay đổi.")

                if (current.access != initial.access) {
                    current
                } else {
                    refreshLocked(SavedRefresh(owner, current.refresh))
                }
            } ?: throw error

            request(refreshed.access)
        }

        verifyAccountStillSelected(owner)
        return result
    }

    private suspend fun verifyAccountStillSelected(owner: String) {
        gate.withLock {
            check(active?.person?.id == owner) {
                "Phiên đăng nhập đã thay đổi."
            }
        }
    }

    private suspend fun refreshLocked(saved: SavedRefresh): Session? {
        return try {
            val data = http.call(
                "POST",
                "/api/auth/refresh",
                json("refreshToken" to saved.token)
            ).json()

            accept(data, expectedOwner = saved.owner)
        } catch (error: ApiFailure) {
            if (error.status != 401) throw error

            active = null
            withContext(Dispatchers.IO) { vault.clear() }
            null
        }
    }

    private suspend fun accept(
        data: JSONObject,
        expectedOwner: String? = null,
        expectedRole: UserRole? = null
    ): Session {
        val user = data.getJSONObject("user")
        val role = when (user.getString("role")) {
            "USER" -> UserRole.USER
            "ADMIN" -> UserRole.ADMIN
            else -> error("Vai trò máy chủ trả về không hợp lệ.")
        }

        val person = UserSession(
            id = user.getString("id"),
            displayName = user.getString("displayName"),
            email = user.getString("email"),
            role = role,
            isLocal = false
        )

        check(expectedOwner == null || person.id == expectedOwner) {
            "Máy chủ trả về tài khoản khác với phiên hiện tại."
        }
        check(expectedRole == null || role == expectedRole) {
            "Vai trò tài khoản chưa đúng với luồng đăng nhập."
        }

        val session = Session(
            person = person,
            access = data.getString("accessToken"),
            refresh = data.getString("refreshToken")
        )

        withContext(Dispatchers.IO) {
            vault.put(SavedRefresh(person.id, session.refresh))
        }
        active = session
        return session
    }
}

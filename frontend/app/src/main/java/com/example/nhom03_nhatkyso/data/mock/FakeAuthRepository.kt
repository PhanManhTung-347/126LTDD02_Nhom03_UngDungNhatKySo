package com.example.nhom03_nhatkyso.data.mock

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.example.nhom03_nhatkyso.domain.repository.AuthRepository
import com.example.nhom03_nhatkyso.feature.admin.DemoAdminAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Tài khoản mô phỏng trên thiết bị, không phải Firebase Authentication. */
class FakeAuthRepository(context: Context) : AuthRepository {
    private val prefs = context.applicationContext.getSharedPreferences("nks_demo_users19", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private var failures = 0
    private var blockedUntil = 0L
    companion object {
        const val USER_EMAIL = "user.demo@nhatkyso.vn"
        const val USER2_EMAIL = "user2.demo@nhatkyso.vn"
        const val USER_PASSWORD = "NhatKySo@2026"
    }
    private fun hash(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun saveAccount(name: String, email: String, password: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val json = JSONObject().put("name", name).put("salt", encode(salt))
            .put("hash", encode(hash(password, salt)))
        check(prefs.edit().putString(email, json.toString()).commit()) { "Không lưu được tài khoản demo." }
    }
    override suspend fun login(email: String, password: String): UserSession = withContext(Dispatchers.IO) {
        mutex.withLock {
            NksValidation.requireValid(NksValidation.email(email), NksValidation.loginPassword(password))
            check(SystemClock.elapsedRealtime() >= blockedUntil) { "Nhập sai nhiều lần. Hãy đợi 60 giây." }
            val key = NksValidation.emailKey(email)
            require(key != DemoAdminAuth.EMAIL) { "Hãy đăng nhập admin qua màn đăng nhập chung." }
            if (key in setOf(USER_EMAIL, USER2_EMAIL) && !prefs.contains(key)) {
                saveAccount(if (key == USER_EMAIL) "Nguyễn Hoài Nam" else "Lan Anh", key, USER_PASSWORD)
            }
            val raw = prefs.getString(key, null)
            val account = raw?.let { JSONObject(it) }
            val valid = account != null && MessageDigest.isEqual(
                Base64.decode(account.getString("hash"), Base64.NO_WRAP),
                hash(password, Base64.decode(account.getString("salt"), Base64.NO_WRAP)))
            if (!valid) {
                failures++
                if (failures >= 5) { failures = 0; blockedUntil = SystemClock.elapsedRealtime() + 60_000 }
                error("Email hoặc mật khẩu không chính xác.")
            }
            failures = 0
            UserSession(key, checkNotNull(account).getString("name"), key, UserRole.USER, isLocal = false)
        }
    }
    override suspend fun register(name: String, email: String, password: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            NksValidation.requireValid(NksValidation.displayName(name, required = true),
                NksValidation.email(email), NksValidation.newPassword(password))
            val key = NksValidation.emailKey(email)
            require(key !in setOf(USER_EMAIL, USER2_EMAIL, DemoAdminAuth.EMAIL) && !prefs.contains(key)) {
                "Email đã được sử dụng. Hãy chọn email khác."
            }
            saveAccount(NksValidation.clean(name), key, password)
        }
    }
    override suspend fun requestPasswordReset(email: String) {
        NksValidation.requireValid(NksValidation.email(email))
        error("Bản demo chưa gửi email đặt lại mật khẩu. Dùng tài khoản demo hoặc tạo một tài khoản thử khác.")
    }
}
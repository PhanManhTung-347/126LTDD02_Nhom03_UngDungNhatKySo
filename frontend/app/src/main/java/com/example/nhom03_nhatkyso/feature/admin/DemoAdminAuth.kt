package com.example.nhom03_nhatkyso.feature.admin

import com.example.nhom03_nhatkyso.core.validation.NksValidation

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// Chỉ là cổng trình diễn UI. Mã OTP cố định KHÔNG phải xác thực đa yếu tố thật.
class DemoAdminAuth(context: Context) {
    private val prefs = context.getSharedPreferences("a16_demo_auth", Context.MODE_PRIVATE)
    private var failures = 0
    private var blockedUntil = 0L
    @Volatile private var pendingUntil = 0L
    fun hasPendingChallenge(): Boolean = pendingUntil > clock
    fun clearChallenge() { pendingUntil = 0L }
    private val clock get() = SystemClock.elapsedRealtime()
    companion object {
        const val EMAIL = "admin.demo@nhatkyso.vn"
        const val INITIAL_PASSWORD = "NhatKySo@2026"
        const val OTP = "248610"
    }
    private fun hash(value: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(value.toCharArray(), salt, 120000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }
    private fun checkPassword(password: String): Boolean {
        val stored = prefs.getString("hash", null) ?: return password == INITIAL_PASSWORD
        val salt = Base64.decode(prefs.getString("salt", ""), Base64.NO_WRAP)
        return MessageDigest.isEqual(Base64.decode(stored, Base64.NO_WRAP), hash(password, salt))
    }
    private fun gate() {
        require(clock >= blockedUntil) { "Bạn đã nhập sai nhiều lần. Thử lại sau 60 giây." }
    }
    private fun failure(): Nothing {
        failures++
        if (failures >= 5) { blockedUntil = clock + 60000; failures = 0 }
        error("Thông tin xác nhận không đúng.")
    }
    suspend fun begin(email: String, password: String) = withContext(Dispatchers.IO) {
        gate()
        NksValidation.requireValid(NksValidation.email(email), NksValidation.loginPassword(password))
        if (email.trim() != EMAIL || !checkPassword(password)) failure()
        failures = 0; pendingUntil = clock + 120000
    }
    fun verifyOtp(code: String) {
        gate()
        NksValidation.requireValid(NksValidation.otp(code))
        require(pendingUntil > clock) { "Phiên xác minh đã hết hạn. Đăng nhập lại." }
        if (code.trim() != OTP) failure()
        failures = 0; pendingUntil = 0
    }
    suspend fun change(current: String, next: String, repeated: String, otp: String, recovery: Boolean) =
        withContext(Dispatchers.IO) {
            gate()
            NksValidation.requireValid(NksValidation.otp(otp))
            if (otp.trim() != OTP || (!recovery && !checkPassword(current))) failure()
            NksValidation.requireValid(NksValidation.newPassword(next, admin = true),
                NksValidation.confirmation(next, repeated))
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val encoded = Base64.encodeToString(hash(next, salt), Base64.NO_WRAP)
            check(prefs.edit().putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("hash", encoded).commit()) { "Không lưu được mật khẩu demo." }
            failures = 0; pendingUntil = 0
        }
}
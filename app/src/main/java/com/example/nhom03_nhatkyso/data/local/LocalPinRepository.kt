package com.example.nhom03_nhatkyso.data.local

import com.example.nhom03_nhatkyso.core.validation.NksValidation

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class PinCheck(val success: Boolean, val retryAfterMillis: Long = 0L)

/** Khóa giao diện cục bộ; không mã hóa các file nhật ký trên thiết bị. */
class LocalPinRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nks_pin_v14", Context.MODE_PRIVATE)

    @Synchronized fun hasPin(): Boolean =
        prefs.contains("salt") && prefs.contains("hash")

    @Synchronized fun lockOnLeave(): Boolean = prefs.getBoolean("lock_on_leave", true)
    @Synchronized fun biometricEnabled(): Boolean = prefs.getBoolean("biometric", false)

    @Synchronized fun setLockOnLeave(value: Boolean) {
        check(prefs.edit().putBoolean("lock_on_leave", value).commit())
    }

    @Synchronized fun setBiometricEnabled(value: Boolean) {
        check(prefs.edit().putBoolean("biometric", value).commit())
    }

    @Synchronized fun setPin(pin: CharArray) {
        NksValidation.requireValid(NksValidation.pin(pin))
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(pin, salt)
        check(prefs.edit()
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .putInt("fails", 0).putLong("blocked_until", 0L)
            .putBoolean("lock_on_leave", true).commit()) { "Không lưu được mã PIN." }
        hash.fill(0)
        salt.fill(0)
    }

    @Synchronized fun verifyPin(pin: CharArray): PinCheck {
        if (!hasPin() || NksValidation.pin(pin) != null) return PinCheck(false)
        val remaining = prefs.getLong("blocked_until", 0L) - System.currentTimeMillis()
        if (remaining > 0) return PinCheck(false, remaining)
        val salt = try { Base64.decode(prefs.getString("salt", ""), Base64.NO_WRAP) } catch (_: IllegalArgumentException) { return PinCheck(false) }
        val expected = try { Base64.decode(prefs.getString("hash", ""), Base64.NO_WRAP) } catch (_: IllegalArgumentException) { return PinCheck(false) }
        val actual = derive(pin, salt)
        val success = MessageDigest.isEqual(expected, actual)
        actual.fill(0); expected.fill(0); salt.fill(0)
        if (success) {
            check(prefs.edit().putInt("fails", 0).putLong("blocked_until", 0L).commit())
            return PinCheck(true)
        }
        val failures = prefs.getInt("fails", 0) + 1
        val until = if (failures >= 5) System.currentTimeMillis() + 30_000L else 0L
        check(prefs.edit().putInt("fails", if (failures >= 5) 0 else failures)
            .putLong("blocked_until", until).commit())
        return PinCheck(false, if (until > 0) 30_000L else 0L)
    }

    /** Chỉ gọi sau khi đã xác thực mã hiện tại hoặc bằng khóa của hệ điều hành. */
    @Synchronized fun clearPin() {
        check(prefs.edit().clear().commit()) { "Không tắt được khóa ứng dụng." }
    }

    private fun derive(pin: CharArray, salt: ByteArray): ByteArray {
        // PBKDF2WithHmacSHA1 có trên Android minSdk 24. PIN chỉ là lớp chặn giao diện.
        val spec = PBEKeySpec(pin, salt, 150_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }
}
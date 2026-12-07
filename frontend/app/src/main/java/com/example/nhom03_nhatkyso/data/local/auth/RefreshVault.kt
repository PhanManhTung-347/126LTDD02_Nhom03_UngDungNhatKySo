package com.example.nhom03_nhatkyso.data.local.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

internal data class SavedRefresh(
    val owner: String,
    val token: String
)

internal class RefreshVault(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "nks_backend_auth",
        Context.MODE_PRIVATE
    )
    private val alias = "nks.backend.auth.v1"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
        }
        val existing = store.getKey(alias, null) as? SecretKey
        if (existing != null) return existing

        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()

        return KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        ).apply {
            init(spec)
        }.generateKey()
    }

    fun put(refresh: SavedRefresh) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())

        val content = JSONObject()
            .put("owner", refresh.owner)
            .put("refresh", refresh.token)
            .toString().toByteArray(Charsets.UTF_8)

        val encrypted = Base64.encodeToString(cipher.doFinal(content), Base64.NO_WRAP)
        val nonce = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)

        check(
            prefs.edit()
                .putString("cipher", encrypted)
                .putString("nonce", nonce)
                .commit()
        ) {
            "Chưa lưu được phiên đăng nhập trên thiết bị."
        }
    }

    fun read(): SavedRefresh? {
        val encrypted = prefs.getString("cipher", null) ?: return null
        val nonce = prefs.getString("nonce", null) ?: return null

        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val parameters = GCMParameterSpec(
                128,
                Base64.decode(nonce, Base64.NO_WRAP)
            )
            cipher.init(Cipher.DECRYPT_MODE, key(), parameters)

            val decoded = cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP))
            val data = JSONObject(String(decoded, Charsets.UTF_8))

            SavedRefresh(
                owner = data.getString("owner"),
                token = data.getString("refresh")
            )
        } catch (_: Exception) {
            clear()
            null
        }
    }

    fun clear() {
        check(prefs.edit().clear().commit()) {
            "Chưa xóa được phiên lưu trên thiết bị."
        }
    }
}

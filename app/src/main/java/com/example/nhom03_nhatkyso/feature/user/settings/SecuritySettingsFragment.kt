package com.example.nhom03_nhatkyso.feature.user.settings

import android.os.Bundle
import android.view.View
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.lifecycle.asLiveData
import com.example.nhom03_nhatkyso.MainActivity
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.ui.showNksDialog
import com.example.nhom03_nhatkyso.core.ui.listenNksDialog
import com.example.nhom03_nhatkyso.core.ui.NksDialogTone
import com.example.nhom03_nhatkyso.data.local.LocalPinRepository
import com.example.nhom03_nhatkyso.databinding.FragmentUserSecuritySettingsBinding

class SecuritySettingsFragment : BaseBindingFragment<FragmentUserSecuritySettingsBinding>(
    R.layout.fragment_user_security_settings, FragmentUserSecuritySettingsBinding::bind
) {
    private val repository by lazy { LocalPinRepository(requireContext()) }
    private var rendering = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configureToolbar(binding.toolbar, "Khóa ứng dụng")
        listenNksDialog(DISABLE_KEY) { launch(PinSecurityActivity.MODE_DISABLE) }
        binding.btnCreate.setOnClickListener { launch(PinSecurityActivity.MODE_CREATE) }
        binding.btnChange.setOnClickListener { launch(PinSecurityActivity.MODE_CHANGE) }
        binding.btnDisable.setOnClickListener {
            showNksDialog("Tắt khóa ứng dụng?", "Bạn cần xác thực mã PIN trước khi tắt khóa.",
                NksDialogTone.DANGER, "Tiếp tục", "Giữ khóa", DISABLE_KEY)
        }
        binding.btnLockNow.setOnClickListener {
            (requireActivity() as MainActivity).lockImmediately()
        }
        binding.switchLeave.setOnCheckedChangeListener { _, checked ->
            if (!rendering) {
                try { repository.setLockOnLeave(checked) }
                catch (error: Exception) { showMessage("Chưa lưu được", error.message ?: "Vui lòng thử lại."); render() }
            }
        }
        binding.switchBiometric.setOnCheckedChangeListener { _, checked ->
            if (rendering) return@setOnCheckedChangeListener
            if (!checked) {
                repository.setBiometricEnabled(false)
                render()
            } else enableBiometric()
        }
        render()
    }

    override fun onResume() { super.onResume(); if (view != null) render() }

    private fun launch(mode: String) {
        (requireActivity() as MainActivity).beginInternalPinFlow()
        startActivity(PinSecurityActivity.intent(requireContext(), mode))
    }

    private fun enableBiometric() {
        val auth = BiometricManager.Authenticators.BIOMETRIC_WEAK
        if (BiometricManager.from(requireContext()).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) {
            showMessage("Chưa có sinh trắc học", "Hãy đăng ký vân tay hoặc khuôn mặt trong Cài đặt của thiết bị.")
            render()
            return
        }
        BiometricPrompt(this, ContextCompat.getMainExecutor(requireContext()),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    repository.setBiometricEnabled(true)
                    if (view != null) render()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (view != null) render()
                }
            }).authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle("Bật mở khóa bằng sinh trắc học")
            .setSubtitle("Xác thực để dùng sinh trắc học của thiết bị")
            .setAllowedAuthenticators(auth)
            .setNegativeButtonText("Để sau").build())
    }

    private fun render() {
        val enabled = repository.hasPin()
        rendering = true
        binding.emptyPanel.visibility = if (enabled) View.GONE else View.VISIBLE
        binding.activePanel.visibility = if (enabled) View.VISIBLE else View.GONE
        binding.switchLeave.isChecked = repository.lockOnLeave()
        binding.switchBiometric.isChecked = repository.biometricEnabled()
        rendering = false
    }

    companion object { private const val DISABLE_KEY = "security.disable.confirm" }
}
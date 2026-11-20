package com.example.nhom03_nhatkyso.feature.user.settings

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.data.local.LocalPinRepository
import com.example.nhom03_nhatkyso.databinding.ActivityPinSecurityBinding

class PinSecurityActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPinSecurityBinding
    private lateinit var repository: LocalPinRepository
    private val digits = StringBuilder()
    private var firstPin: CharArray? = null
    private var mode = MODE_UNLOCK
    private var stage = STAGE_UNLOCK
    private var biometricPrompt: BiometricPrompt? = null

    private val credential = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && stage == STAGE_RECOVERY) {
            stage = STAGE_NEW
            render()
        } else if (stage == STAGE_RECOVERY) {
            showError("Chưa xác thực được chủ thiết bị.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE)
        )
        repository = LocalPinRepository(this)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_UNLOCK
        if (mode !in setOf(MODE_UNLOCK, MODE_CREATE, MODE_CHANGE, MODE_DISABLE) ||
            (mode == MODE_CREATE && repository.hasPin()) ||
            (mode != MODE_CREATE && !repository.hasPin())) {
            finish()
            return
        }
        // Không lưu mã PIN trong Bundle: xoay máy sẽ bắt đầu lại bước nhập mã.
        stage = when (mode) {
            MODE_CREATE -> STAGE_NEW
            MODE_CHANGE, MODE_DISABLE -> STAGE_CURRENT
            else -> STAGE_UNLOCK
        }
        binding = ActivityPinSecurityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        binding.btnBack.setOnClickListener { handleBack() }
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { handleBack() }
        })
        val buttons = listOf(binding.digit1, binding.digit2, binding.digit3,
            binding.digit4, binding.digit5, binding.digit6,
            binding.digit7, binding.digit8, binding.digit9, binding.digit0)
        buttons.forEach { button -> button.setOnClickListener { appendDigit(button.text.toString()) } }
        binding.btnDelete.setOnClickListener {
            if (digits.isNotEmpty()) digits.deleteCharAt(digits.length - 1)
            renderDots()
        }
        binding.btnPrimary.setOnClickListener { submit() }
        binding.btnAlternate.setOnClickListener {
            startBiometric(recovery = false)
        }
        binding.btnRecoveryBiometric.setOnClickListener { startBiometric(recovery = true) }
        binding.btnForgot.setOnClickListener { stage = STAGE_RECOVERY; digits.clear(); render() }
        binding.btnCredential.setOnClickListener { startDeviceCredential() }
        binding.btnReturn.setOnClickListener {
            stage = if (mode == MODE_UNLOCK) STAGE_UNLOCK else STAGE_CURRENT
            render()
        }
        render()
    }

    private fun appendDigit(digit: String) {
        if (stage == STAGE_RECOVERY || digits.length == 6) return
        digits.append(digit)
        showError("")
        renderDots()
    }

    private fun renderDots() {
        binding.tvDots.text = (0 until 6).joinToString("  ") { if (it < digits.length) "●" else "○" }
        binding.btnPrimary.isEnabled = digits.length == 6
    }

    private fun submit() {
        if (digits.length != 6 || stage == STAGE_RECOVERY) return
        val pin = CharArray(6) { digits[it] }
        digits.clear()
        when (stage) {
            STAGE_UNLOCK, STAGE_CURRENT -> {
                val checked = repository.verifyPin(pin)
                pin.fill('\u0000')
                when {
                    checked.retryAfterMillis > 0L ->
                        showError("Đã thử nhiều lần. Vui lòng đợi 30 giây rồi thử lại.")
                    !checked.success -> showError("Mã PIN không đúng. Vui lòng thử lại.")
                    stage == STAGE_UNLOCK -> done()
                    mode == MODE_DISABLE -> { repository.clearPin(); done() }
                    else -> { stage = STAGE_NEW; render(); return }
                }
                renderDots()
            }
            STAGE_NEW -> {
                firstPin?.fill('\u0000')
                firstPin = pin
                stage = STAGE_CONFIRM
                render()
            }
            STAGE_CONFIRM -> {
                val original = firstPin
                if (original == null || !original.contentEquals(pin)) {
                    pin.fill('\u0000')
                    original?.fill('\u0000')
                    firstPin = null
                    stage = STAGE_NEW
                    render()
                    showError("Mã xác nhận không khớp. Hãy tạo lại mã PIN.")
                    return
                }
                try { repository.setPin(pin); done() }
                catch (error: Exception) { showError(error.message ?: "Không lưu được mã PIN.") }
                finally { pin.fill('\u0000'); original.fill('\u0000'); firstPin = null }
            }
        }
    }

    private fun startBiometric(recovery: Boolean) {
        val allowed = if (recovery) BiometricManager.Authenticators.BIOMETRIC_STRONG
        else BiometricManager.Authenticators.BIOMETRIC_WEAK
        if ((!recovery && !repository.biometricEnabled()) ||
            BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            showError("Sinh trắc học chưa sẵn sàng. Hãy dùng khóa màn hình thiết bị.")
            return
        }
        biometricPrompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    biometricPrompt = null
                    if (recovery && stage == STAGE_RECOVERY) {
                        stage = STAGE_NEW
                        render()
                    } else if (!recovery && stage == STAGE_UNLOCK) done()
                    else if (!recovery && stage == STAGE_CURRENT) {
                        if (mode == MODE_DISABLE) { repository.clearPin(); done() }
                        else { stage = STAGE_NEW; render() }
                    }
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    biometricPrompt = null
                    showError("Xác thực chưa thành công. Bạn có thể nhập PIN.")
                }
            })
        val prompt = BiometricPrompt.PromptInfo.Builder()
            .setTitle(if (recovery) "Lấy lại quyền truy cập" else "Mở Nhật Ký Số")
            .setSubtitle("Xác thực bằng sinh trắc học của thiết bị")
            .setAllowedAuthenticators(allowed)
            .setNegativeButtonText("Dùng mã PIN")
            .build()
        biometricPrompt?.authenticate(prompt)
    }

    @Suppress("DEPRECATION")
    private fun startDeviceCredential() {
        val manager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!manager.isDeviceSecure) {
            showError("Thiết bị chưa đặt khóa màn hình nên không thể đặt lại PIN.")
            return
        }
        val challenge = manager.createConfirmDeviceCredentialIntent(
            "Xác thực chủ thiết bị", "Xác thực để đặt lại mã PIN Nhật Ký Số")
        if (challenge == null) showError("Thiết bị không hỗ trợ xác thực này.")
        else credential.launch(challenge)
    }

    private fun render() {
        digits.clear()
        showError("")
        val recovery = stage == STAGE_RECOVERY
        binding.pinPanel.visibility = if (recovery) View.GONE else View.VISIBLE
        binding.recoveryPanel.visibility = if (recovery) View.VISIBLE else View.GONE
        binding.tvToolbar.text = when (stage) {
            STAGE_RECOVERY -> "Quên mã PIN"
            STAGE_UNLOCK -> "Khóa ứng dụng"
            STAGE_CURRENT -> "Xác thực PIN hiện tại"
            STAGE_CONFIRM -> "Xác nhận mã PIN"
            else -> "Tạo mã PIN"
        }
        binding.tvTitle.text = when (stage) {
            STAGE_UNLOCK -> "Nhật ký của riêng bạn"
            STAGE_CURRENT -> "Xác nhận trước khi đổi PIN"
            STAGE_CONFIRM -> "Nhập lại mã PIN"
            else -> "Tạo mã PIN"
        }
        binding.tvDescription.text = when (stage) {
            STAGE_UNLOCK, STAGE_CURRENT -> "Nhập mã PIN 6 chữ số để mở ứng dụng."
            STAGE_CONFIRM -> "Nhập lại 6 chữ số để xác nhận mã vừa tạo."
            else -> "Đặt mã PIN gồm 6 chữ số để bảo vệ ứng dụng."
        }
        binding.tvHint.text = if (stage == STAGE_NEW || stage == STAGE_CONFIRM)
            "Hãy ghi nhớ mã. Không chia sẻ mã PIN với người khác."
        else "Nội dung chỉ hiển thị sau khi xác thực."
        binding.btnPrimary.text = when (stage) {
            STAGE_UNLOCK -> "Mở khóa"
            STAGE_CURRENT -> if (mode == MODE_DISABLE) "Tắt khóa ứng dụng" else "Xác nhận mã hiện tại"
            STAGE_CONFIRM -> "Xác nhận mã PIN"
            else -> "Tiếp tục"
        }
        val canBio = repository.biometricEnabled() &&
                BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS
        binding.btnAlternate.visibility = if (!recovery &&
            ((stage == STAGE_UNLOCK || stage == STAGE_CURRENT) && canBio)) View.VISIBLE else View.GONE
        binding.btnRecoveryBiometric.isEnabled =
            BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                    BiometricManager.BIOMETRIC_SUCCESS
        binding.btnForgot.visibility = if (stage == STAGE_UNLOCK || stage == STAGE_CURRENT) View.VISIBLE else View.GONE
        binding.btnCredential.isEnabled =
            (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure
        renderDots()
    }

    private fun handleBack() {
        if (stage == STAGE_RECOVERY) {
            stage = if (mode == MODE_UNLOCK) STAGE_UNLOCK else STAGE_CURRENT
            render()
        } else {
            setResult(Activity.RESULT_CANCELED)
            finish()
        }
    }

    private fun showError(message: String) {
        binding.tvError.text = message
        binding.tvRecoveryError.text = message
    }

    private fun done() { setResult(Activity.RESULT_OK); finish() }

    override fun onDestroy() {
        firstPin?.fill('\u0000')
        digits.clear()
        biometricPrompt = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_MODE = "mode"
        const val MODE_UNLOCK = "unlock"
        const val MODE_CREATE = "create"
        const val MODE_CHANGE = "change"
        const val MODE_DISABLE = "disable"
        private const val STAGE_UNLOCK = "unlock"
        private const val STAGE_CURRENT = "current"
        private const val STAGE_NEW = "new"
        private const val STAGE_CONFIRM = "confirm"
        private const val STAGE_RECOVERY = "recovery"
        fun intent(context: Context, mode: String): Intent =
            Intent(context, PinSecurityActivity::class.java).putExtra(EXTRA_MODE, mode)
    }
}
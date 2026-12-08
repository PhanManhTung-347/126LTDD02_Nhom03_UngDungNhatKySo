package com.example.nhom03_nhatkyso.feature.auth

import android.content.MutableContextWrapper
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.core.view.isVisible
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.BuildConfig
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.ui.viewModelFactory
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.core.validation.ValidationUi
import com.example.nhom03_nhatkyso.databinding.FragmentAuthLoginBinding
import com.example.nhom03_nhatkyso.domain.model.LoginDestination
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.example.nhom03_nhatkyso.feature.auth.viewmodel.RoleLoginViewModel
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.launch

class LoginFragment : BaseBindingFragment<FragmentAuthLoginBinding>(
    R.layout.fragment_auth_login,
    FragmentAuthLoginBinding::bind
) {
    private val vm: RoleLoginViewModel by viewModels {
        viewModelFactory { RoleLoginViewModel(appContainer().roleLoginRepository) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        ValidationUi.watch(binding.tilEmail, 254, NksValidation::email)
        ValidationUi.watch(binding.tilPassword) {
            NksValidation.loginPassword(it)
        }

        binding.btnLoginBack.setOnClickListener {
            findNavController().navigate(
                R.id.introFragment,
                null,
                NavOptions.Builder().setPopUpTo(R.id.nav_root, false).build()
            )
        }

        binding.btnLogin.setOnClickListener {
            vm.login(
                binding.edtEmail.text?.toString().orEmpty(),
                binding.edtPassword.text?.toString().orEmpty()
            )
        }

        binding.btnRegister.setOnClickListener {
            findNavController().navigate(R.id.registerFragment)
        }

        binding.btnForgot.setOnClickListener {
            findNavController().navigate(R.id.forgotPasswordFragment)
        }

        binding.btnLocal.setOnClickListener {
            SessionNavigator.enter(
                requireActivity(),
                UserSession("local", "Bạn", "", isLocal = true)
            )
        }

        binding.btnGoogle.setOnClickListener { signInWithGoogle() }
        binding.btnFacebook.setOnClickListener { explainSocialLogin() }

        vm.state.observe(viewLifecycleOwner) { state ->
            binding.tilEmail.error = state.emailError
            binding.tilPassword.error = state.passwordError
            binding.tvLoginError.text = state.message
            binding.tvLoginError.isVisible = !state.message.isNullOrBlank()
            binding.loginProgress.isVisible = state.busy
            binding.btnLogin.text = if (state.busy) "Đang xác thực…" else "Đăng nhập"

            listOf(
                binding.btnLoginBack,
                binding.btnLogin,
                binding.btnRegister,
                binding.btnForgot,
                binding.btnLocal,
                binding.btnGoogle,
                binding.btnFacebook,
                binding.edtEmail,
                binding.edtPassword
            ).forEach { it.isEnabled = !state.busy }

            state.verifyEmail?.let { email ->
                vm.consumeDestination()
                binding.edtPassword.text?.clear()
                findNavController().navigate(
                    R.id.userOtpFragment,
                    UserOtpFragment.args(email, "verify")
                )
                return@observe
            }

            val target = state.destination ?: return@observe
            vm.consumeDestination()
            binding.edtPassword.text?.clear()

            when (target) {
                is LoginDestination.SignedIn ->
                    SessionNavigator.enter(requireActivity(), target.session)
                LoginDestination.AdminOtp ->
                    SessionNavigator.adminChallenge(requireActivity())
            }
        }
    }

    private fun signInWithGoogle() {
        val clientId = BuildConfig.NKS_GOOGLE_WEB_CLIENT_ID.trim()
        if (clientId.isBlank()) {
            showMessage(
                "Đăng nhập Google",
                "Chưa cấu hình Web Client ID cho ứng dụng."
            )
            return
        }

        val activity = requireActivity()
        val button = binding.btnGoogle
        button.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val option = GetSignInWithGoogleOption.Builder(clientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(option)
                    .build()

                val credential = CredentialManager.create(activity.applicationContext)
                    .getCredential(
                        context = MutableContextWrapper(activity),
                        request = request
                    ).credential

                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    vm.loginWithGoogle(googleCredential.idToken)
                } else {
                    showMessage(
                        "Đăng nhập Google",
                        "Google trả về thông tin đăng nhập không hợp lệ."
                    )
                }
            } catch (_: GetCredentialCancellationException) {
                // Người dùng đóng trình chọn tài khoản.
            } catch (error: NoCredentialException) {
                if (BuildConfig.DEBUG) {
                    Log.w("NksGoogleAuth", "${error.type} - ${error.message}")
                }
                showMessage(
                    "Đăng nhập Google",
                    "Không tìm thấy tài khoản Google khả dụng trên thiết bị."
                )
            } catch (error: GetCredentialException) {
                if (BuildConfig.DEBUG) {
                    Log.w("NksGoogleAuth", "${error.type} - ${error.message}")
                }
                showMessage(
                    "Đăng nhập Google",
                    "Không mở được trình đăng nhập Google. Hãy thử lại."
                )
            } catch (_: GoogleIdTokenParsingException) {
                if (BuildConfig.DEBUG) {
                    Log.w("NksGoogleAuth", "Không đọc được Google ID token.")
                }
                showMessage(
                    "Đăng nhập Google",
                    "Không đọc được thông tin đăng nhập từ Google."
                )
            } finally {
                button.isEnabled = vm.state.value?.busy != true
            }
        }
    }

    private fun explainSocialLogin() {
        showMessage(
            "Đăng nhập bằng Facebook",
            "Đăng nhập bằng Facebook chưa được kết nối. Bạn có thể dùng email hoặc Google."
        )
    }
}
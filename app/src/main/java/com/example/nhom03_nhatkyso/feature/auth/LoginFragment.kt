package com.example.nhom03_nhatkyso.feature.auth

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.auth.SessionNavigator
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.ui.viewModelFactory
import com.example.nhom03_nhatkyso.databinding.FragmentAuthLoginBinding
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.core.validation.ValidationUi

class LoginFragment : BaseBindingFragment<FragmentAuthLoginBinding>(
    R.layout.fragment_auth_login, FragmentAuthLoginBinding::bind
) {
    private val vm: RoleLoginViewModel by viewModels {
        viewModelFactory { RoleLoginViewModel(appContainer().roleLoginRepository) }
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        ValidationUi.watch(binding.tilEmail, 254,
            NksValidation::email)
        ValidationUi.watch(binding.tilPassword) {
            NksValidation.loginPassword(it)
        }
        binding.btnLoginBack.setOnClickListener {
            findNavController().navigate(R.id.introFragment, null,
                androidx.navigation.NavOptions.Builder().setPopUpTo(R.id.nav_root, false).build())
        }
        binding.btnLogin.setOnClickListener {
            vm.login(binding.edtEmail.text?.toString().orEmpty(),
                binding.edtPassword.text?.toString().orEmpty())
        }
        binding.btnRegister.setOnClickListener { findNavController().navigate(R.id.registerFragment) }
        binding.btnForgot.setOnClickListener { findNavController().navigate(R.id.forgotPasswordFragment) }
        binding.btnLocal.setOnClickListener {
            SessionNavigator.enter(requireActivity(), UserSession("local", "Bạn", "", isLocal = true))
        }
        binding.btnGoogle.setOnClickListener { explainSocialLogin() }
        binding.btnFacebook.setOnClickListener { explainSocialLogin() }
        vm.state.observe(viewLifecycleOwner) { state ->
            binding.tilEmail.error = state.emailError
            binding.tilPassword.error = state.passwordError
            binding.tvLoginError.text = state.message
            binding.tvLoginError.isVisible = !state.message.isNullOrBlank()
            binding.loginProgress.isVisible = state.busy
            binding.btnLogin.text = if (state.busy) "Đang xác thực…" else "Đăng nhập"
            listOf(binding.btnLoginBack, binding.btnLogin, binding.btnRegister, binding.btnForgot, binding.btnLocal,
                binding.btnGoogle, binding.btnFacebook, binding.edtEmail, binding.edtPassword)
                .forEach { it.isEnabled = !state.busy }
            val target = state.destination ?: return@observe
            vm.consumeDestination()
            binding.edtPassword.text?.clear()
            when (target) {
                is LoginDestination.SignedIn -> SessionNavigator.enter(requireActivity(), target.session)
                LoginDestination.AdminOtp -> SessionNavigator.adminChallenge(requireActivity())
            }
        }
    }
    private fun explainSocialLogin() = showMessage("Đăng nhập bằng tài khoản",
        "Bạn có thể đăng nhập bằng tài khoản demo hoặc tài khoản đã đăng ký trên thiết bị này. Google và Facebook cần kết nối OAuth.")
}
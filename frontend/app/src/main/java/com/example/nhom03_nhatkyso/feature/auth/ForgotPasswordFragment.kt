package com.example.nhom03_nhatkyso.feature.auth

import com.example.nhom03_nhatkyso.feature.auth.viewmodel.AuthAction

import com.example.nhom03_nhatkyso.feature.auth.viewmodel.AuthViewModel

import com.example.nhom03_nhatkyso.core.validation.*

import android.os.Bundle
import android.view.View
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.databinding.FragmentAuthForgotPasswordBinding

class ForgotPasswordFragment : BaseBindingFragment<FragmentAuthForgotPasswordBinding>(
    R.layout.fragment_auth_forgot_password, FragmentAuthForgotPasswordBinding::bind
) {
    private val vm: AuthViewModel by viewModels { viewModelFactory { AuthViewModel(appContainer().authRepository) } }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        ValidationUi.watch(binding.tilEmail, 254, NksValidation::email)
        configureToolbar(binding.toolbar, getString(R.string.forgot_title), large = true)
        binding.btnLogin.setOnClickListener { findNavController().popBackStack() }
        binding.btnSend.setOnClickListener { vm.forgot(binding.edtEmail.text.toString().trim()) }
        vm.state.observe(viewLifecycleOwner) { state ->
            binding.edtEmail.isEnabled = !state.busy
            binding.btnSend.isEnabled = !state.busy
            binding.tilEmail.error = state.errors["email"]
            binding.tvError.text = state.message.orEmpty()
            if (state.action == AuthAction.RESET) {
                vm.consumeAction()
                findNavController().navigate(
                    R.id.userOtpFragment,
                    UserOtpFragment.args(binding.edtEmail.text.toString().trim(), "reset")
                )
            }
        }
    }
}

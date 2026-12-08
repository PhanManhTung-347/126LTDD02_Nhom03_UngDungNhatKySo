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
import com.example.nhom03_nhatkyso.databinding.FragmentAuthRegisterBinding

class RegisterFragment : BaseBindingFragment<FragmentAuthRegisterBinding>(R.layout.fragment_auth_register, FragmentAuthRegisterBinding::bind) {
    private val vm: AuthViewModel by viewModels { viewModelFactory { AuthViewModel(appContainer().authRepository) } }
    private var termsAccepted = false
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        ValidationUi.watch(binding.tilDisplayName, 80) { NksValidation.displayName(it, required = true) }
        ValidationUi.watch(binding.tilEmail, 254, NksValidation::email)
        ValidationUi.watch(binding.tilPassword) { NksValidation.newPassword(it) }
        ValidationUi.watch(binding.tilConfirmPassword) { NksValidation.confirmation(binding.edtPassword.text.toString(), it) }
        configureToolbar(binding.toolbar, getString(R.string.register_title), large = true)
        termsAccepted = savedInstanceState?.getBoolean("terms") ?: false
        renderTerms()
        binding.btnTerms.setOnClickListener { termsAccepted = !termsAccepted; renderTerms() }
        binding.btnLogin.setOnClickListener { findNavController().popBackStack() }
        binding.btnRegister.setOnClickListener {
            vm.register(binding.edtDisplayName.text.toString().trim(), binding.edtEmail.text.toString().trim(),
                binding.edtPassword.text.toString(), binding.edtConfirmPassword.text.toString(), termsAccepted)
        }
        vm.state.observe(viewLifecycleOwner) { state ->
            binding.edtEmail.isEnabled = !state.busy
            binding.btnRegister.isEnabled = !state.busy
            binding.tvError.text = state.errors["terms"] ?: state.message.orEmpty()
            binding.tilDisplayName.error = state.errors["name"]
            binding.tilEmail.error = state.errors["email"]
            binding.tilPassword.error = state.errors["password"]
            binding.tilConfirmPassword.error = state.errors["confirm"]
            if (state.action == AuthAction.REGISTER) {
                vm.consumeAction()
                findNavController().navigate(
                    R.id.userOtpFragment,
                    UserOtpFragment.args(binding.edtEmail.text.toString().trim(), "verify")
                )
            }
        }
    }
    private fun renderTerms() {
        binding.btnTerms.isSelected = termsAccepted
        androidx.core.view.ViewCompat.setStateDescription(binding.btnTerms, if (termsAccepted) "Đã đồng ý" else "Chưa đồng ý")
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("terms", termsAccepted); super.onSaveInstanceState(outState)
    }
}

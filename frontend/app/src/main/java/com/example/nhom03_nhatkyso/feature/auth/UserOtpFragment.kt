package com.example.nhom03_nhatkyso.feature.auth

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.viewModelFactory
import com.example.nhom03_nhatkyso.databinding.FragmentAuthUserOtpBinding
import com.example.nhom03_nhatkyso.feature.auth.viewmodel.UserOtpViewModel

class UserOtpFragment : BaseBindingFragment<FragmentAuthUserOtpBinding>(
    R.layout.fragment_auth_user_otp, FragmentAuthUserOtpBinding::bind
) {
    private val vm: UserOtpViewModel by viewModels {
        viewModelFactory { UserOtpViewModel(appContainer().remoteAuth) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val email = requireNotNull(requireArguments().getString("email"))
        val reset = requireArguments().getString("mode") == "reset"
        configureToolbar(binding.toolbar, if (reset) "Đặt lại mật khẩu" else "Xác thực email")
        binding.tvEmail.text = "Mã xác thực gửi đến $email. Nếu chưa có mã, bấm Gửi lại mã."
        binding.edtPassword.isVisible = reset
        binding.edtRepeat.isVisible = reset
        binding.btnResend.setOnClickListener { vm.resend(email, reset) }
        binding.btnConfirm.setOnClickListener {
            vm.confirm(email, reset, binding.edtCode.text.toString().trim(),
                binding.edtPassword.text.toString(), binding.edtRepeat.text.toString())
        }
        vm.state.observe(viewLifecycleOwner) { state ->
            binding.btnConfirm.isEnabled = !state.busy
            binding.btnResend.isEnabled = !state.busy
            binding.tvStatus.text = if (state.busy) "Đang xử lý…" else state.message
            if (state.completed) {
                vm.consumeCompletion()
                binding.edtCode.text?.clear()
                binding.edtPassword.text?.clear()
                binding.edtRepeat.text?.clear()
                val message = if (reset) "Đã đổi mật khẩu. Hãy đăng nhập lại." else "Email đã được xác thực."
                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                val nav = findNavController()
                if (!nav.popBackStack(R.id.loginFragment, false)) {
                    nav.navigate(R.id.loginFragment, null,
                        NavOptions.Builder().setPopUpTo(R.id.nav_root, false).build())
                }
            }
        }
    }

    internal companion object {
        fun args(email: String, mode: String) = bundleOf("email" to email, "mode" to mode)
    }
}

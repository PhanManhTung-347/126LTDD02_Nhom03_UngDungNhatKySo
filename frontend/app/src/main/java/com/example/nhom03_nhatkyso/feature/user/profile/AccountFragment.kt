package com.example.nhom03_nhatkyso.feature.user.profile

import com.example.nhom03_nhatkyso.core.ui.userSessionOrLogin
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.lifecycle.asLiveData
import androidx.core.os.bundleOf
import androidx.navigation.NavOptions
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.NksDialogTone
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.listenNksDialog
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.ui.showNksDialog
import com.example.nhom03_nhatkyso.databinding.FragmentUserAccountBinding

class AccountFragment : BaseBindingFragment<FragmentUserAccountBinding>(
    R.layout.fragment_user_account, FragmentUserAccountBinding::bind
) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val user = userSessionOrLogin() ?: return
        setupToolbar()
        listenNksDialog("profile.logout") { logoutIfAllowed() }
        binding.tvName.text = user.displayName
        binding.tvEmail.text = user.email.takeIf { it.isNotBlank() }
            ?: "Chưa sử dụng email · Chế độ cục bộ"
        binding.itemDevice.tvTitle.text = if (user.isLocal) "Thiết bị hiện tại" else "Thiết bị đăng nhập"
        binding.itemDevice.tvSubtitle.text = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"
        binding.itemDevice.root.setOnClickListener {
            if (user.isLocal) showNksDialog("Thiết bị hiện tại", binding.itemDevice.tvSubtitle.text.toString())
            else rootNav().navigate(R.id.cloudToolsFragment, bundleOf("account" to true))
        }
        binding.itemPassword.tvTitle.text = "Đổi mật khẩu"
        binding.itemPassword.tvSubtitle.text = if (user.isLocal) "Chế độ cục bộ không dùng mật khẩu tài khoản" else "Đổi mật khẩu trên máy chủ"
        binding.itemPassword.root.setOnClickListener {
            if (user.isLocal) showNksDialog("Mật khẩu tài khoản", "Hãy đăng nhập bằng tài khoản Nhật Ký Số.")
            else rootNav().navigate(R.id.cloudToolsFragment, bundleOf("account" to true))
        }
        binding.itemDevice.root.setBackgroundResource(R.drawable.bg_nks_card_line)
        binding.itemPassword.root.setBackgroundResource(R.drawable.bg_nks_card_line)
        binding.btnLogout.setOnClickListener {
            if (hasActiveActivity()) showActiveNotice()
            else showNksDialog("Đăng xuất tài khoản?",
                "Dữ liệu đã lưu vẫn được giữ trên thiết bị. Bạn sẽ quay lại màn hình đăng nhập.",
                tone = NksDialogTone.DANGER, confirmText = "Đăng xuất", cancelText = "Ở lại",
                requestKey = "profile.logout")
        }
        appContainer().profileRepository.profiles.asLiveData().observe(viewLifecycleOwner) { profiles ->
            binding.tvName.text = profiles.firstOrNull { it.userId == user.id }?.fullName ?: user.displayName
        }
    }

    private fun hasActiveActivity(): Boolean {
        val user = appContainer().session ?: return false
        return appContainer().activityRepository.entries.value.any {
            it.userId == user.id && !it.isDeleted && it.endedAt == null
        }
    }

    private fun showActiveNotice() = showNksDialog("Hoạt động đang được ghi",
        "Hãy lưu hoặc hủy hoạt động đang theo dõi trước khi đăng xuất, để dữ liệu của bạn được xử lý đầy đủ.",
        tone = NksDialogTone.WARNING)

    private fun logoutIfAllowed() {
        if (appContainer().session == null) return
        // Kiểm tra lại lúc xác nhận; không chỉ dựa vào trạng thái lúc mở hộp thoại.
        if (hasActiveActivity()) { showActiveNotice(); return }
        com.example.nhom03_nhatkyso.feature.auth.SessionNavigator.logout(requireActivity())
    }

    private fun setupToolbar() = configureToolbar(binding.toolbar, "Tài khoản & thiết bị", large = true)

    override fun onResume() {
        super.onResume()
        if (view != null && appContainer().session != null) setupToolbar()
    }
}

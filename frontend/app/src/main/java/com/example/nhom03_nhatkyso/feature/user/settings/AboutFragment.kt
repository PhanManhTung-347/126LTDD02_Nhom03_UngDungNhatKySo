package com.example.nhom03_nhatkyso.feature.user.settings

import android.os.Bundle
import android.view.View
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.databinding.FragmentUserAboutBinding

class AboutFragment : BaseBindingFragment<FragmentUserAboutBinding>(
    R.layout.fragment_user_about, FragmentUserAboutBinding::bind
) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configureToolbar(binding.toolbar, "Về Nhật ký số")
        @Suppress("DEPRECATION")
        val version = requireContext().packageManager
            .getPackageInfo(requireContext().packageName, 0).versionName.orEmpty()
        binding.tvVersion.text = "Phiên bản ${version.ifBlank { "không rõ" }}"
        binding.itemLocal.tvTitle.text = "Dữ liệu trên thiết bị"
        binding.itemLocal.tvSubtitle.text = "Chủ động sao lưu trong Quản lý dữ liệu."
        binding.itemLocal.root.setOnClickListener { rootNav().navigate(R.id.dataManagementFragment) }
        binding.itemPermissions.tvTitle.text = "Quyền truy cập"
        binding.itemPermissions.tvSubtitle.text = "Bạn quyết định ảnh, vị trí và thông báo."
        binding.itemPermissions.root.setOnClickListener { rootNav().navigate(R.id.appPermissionsFragment) }
    }
}
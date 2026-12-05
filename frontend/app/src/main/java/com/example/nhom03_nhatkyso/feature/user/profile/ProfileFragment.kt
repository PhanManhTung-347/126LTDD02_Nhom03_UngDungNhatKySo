package com.example.nhom03_nhatkyso.feature.user.profile

import com.example.nhom03_nhatkyso.core.ui.userSessionOrLogin
import com.example.nhom03_nhatkyso.feature.user.sharing.SharingPage
import com.example.nhom03_nhatkyso.feature.user.sharing.openSharing
import android.os.Bundle
import android.text.format.Formatter
import android.view.View
import androidx.core.content.ContextCompat
import androidx.lifecycle.asLiveData
import androidx.lifecycle.lifecycleScope
import androidx.fragment.app.viewModels
import com.example.nhom03_nhatkyso.feature.user.sharing.bindNotificationBell
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.ui.showNksDialog
import com.example.nhom03_nhatkyso.core.ui.viewModelFactory
import com.example.nhom03_nhatkyso.databinding.FragmentUserProfileBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProfileFragment : BaseBindingFragment<FragmentUserProfileBinding>(
    R.layout.fragment_user_profile, FragmentUserProfileBinding::bind
) {
    private var avatar: ProfileAvatarBinder? = null
    private val statsVm: ProfileOverviewViewModel by viewModels {
        val container = appContainer()
        viewModelFactory { ProfileOverviewViewModel(checkNotNull(container.session).id,
            container.diaryRepository, container.momentRepository, container.activityRepository) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val user = userSessionOrLogin() ?: return
        val container = appContainer()
        setupToolbar()
        avatar = ProfileAvatarBinder(viewLifecycleOwner, binding.avatar, container.profilePhotoStore)
        binding.btnEditProfile.setOnClickListener { rootNav().navigate(R.id.profileEditFragment) }
        binding.itemShareGroups.tvTitle.setText(R.string.share_groups)
        binding.itemShareGroups.tvSubtitle.setText(R.string.share_groups_subtitle)
        binding.itemShareGroups.root.setBackgroundResource(R.drawable.bg_nks_card_line)
        binding.itemShareGroups.root.setOnClickListener { openSharing(SharingPage.GROUPS) }
        binding.itemSettings.tvTitle.text = "Cài đặt"
        binding.itemSettings.tvSubtitle.text = "Lời nhắc, danh mục và quyền"
        binding.itemData.tvTitle.text = "Quản lý dữ liệu"
        binding.itemData.tvSubtitle.text = "Đang tính dung lượng…"
        binding.itemStats.tvTitle.text = "Thống kê của bạn"
        binding.itemStats.tvSubtitle.text = "Toàn bộ ngày nhật ký, khoảnh khắc và cảm xúc"
        binding.itemAccount.tvTitle.text = "Tài khoản & thiết bị"
        binding.itemAccount.tvSubtitle.text = "Email, thiết bị và đăng xuất"
        listOf(binding.itemSettings.root, binding.itemData.root, binding.itemStats.root,
            binding.itemAccount.root).forEach { it.setBackgroundResource(R.drawable.bg_nks_card_line) }
        binding.itemSettings.root.setOnClickListener { openSettings() }
        binding.itemData.root.setOnClickListener { rootNav().navigate(R.id.dataManagementFragment) }
        binding.itemStats.root.setOnClickListener {
            if (rootNav().currentDestination?.id == R.id.userShellFragment)
                rootNav().navigate(R.id.profileOverviewFragment)
        }
        binding.itemAccount.root.setOnClickListener { rootNav().navigate(R.id.accountFragment) }
        binding.statDays.tvLabel.text = "Ngày nhật ký"
        binding.statActivity.tvLabel.text = "Hoạt động"
        binding.statMoment.tvLabel.text = "Khoảnh khắc"
        binding.statDays.tvValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.nks_accent))
        binding.statActivity.tvValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.nks_mood_happy))
        binding.statMoment.tvValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.nks_mood_sad))
        container.profileRepository.profiles.asLiveData().observe(viewLifecycleOwner) { profiles ->
            val profile = profiles.firstOrNull { it.userId == user.id }
            binding.tvName.text = profile?.fullName ?: user.displayName
            binding.tvBio.text = profile?.bio?.takeIf { it.isNotBlank() }
                ?: "Lưu giữ những điều giản dị mỗi ngày."
            avatar?.bind(profile?.fullName ?: user.displayName, profile?.avatarPath)
        }
        binding.statDays.tvValue.text = "…"
        binding.statActivity.tvValue.text = "…"
        binding.statMoment.tvValue.text = "…"
        statsVm.overview.observe(viewLifecycleOwner) { overview ->
            binding.statDays.tvValue.text = "${overview.diaryDays} ngày"
            binding.statActivity.tvValue.text = overview.finishedActivities.toString()
            binding.statMoment.tvValue.text = overview.moments.toString()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try { container.profileRepository.getOrCreate(user) } catch (error: CancellationException) { throw error } catch (error: Exception) { showNksDialog("Chưa đọc được hồ sơ", error.message.orEmpty()) }
        }
    }

    private fun setupToolbar() {
        configureToolbar(binding.toolbar, "Cá nhân", back = false,
            large = true, white = true, action = R.drawable.ic_nks_settings,
            actionDescription = "Cài đặt") { openSettings() }
        bindNotificationBell(binding.toolbar)
    }

    private fun openSettings() {
        if (rootNav().currentDestination?.id == R.id.userShellFragment)
            rootNav().navigate(R.id.settingsFragment)
    }

    override fun onResume() {
        super.onResume()
        if (view == null || appContainer().session == null) return
        setupToolbar()
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                context.filesDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }
            binding.itemData.tvSubtitle.text = "${Formatter.formatShortFileSize(context, bytes)} · Lưu trên thiết bị"
        }
    }

    override fun onDestroyView() {
        avatar?.clear(); avatar = null
        super.onDestroyView()
    }
}
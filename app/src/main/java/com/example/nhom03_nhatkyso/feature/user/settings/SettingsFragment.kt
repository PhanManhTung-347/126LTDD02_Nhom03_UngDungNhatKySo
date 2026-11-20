package com.example.nhom03_nhatkyso.feature.user.settings

import android.os.Bundle
import android.view.View
import androidx.fragment.app.viewModels
import androidx.lifecycle.asLiveData
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.reminder.DiaryNotifications
import com.example.nhom03_nhatkyso.core.reminder.ReminderTime
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.data.local.LocalPinRepository
import com.example.nhom03_nhatkyso.databinding.FragmentUserSettingsBinding

class SettingsFragment : BaseBindingFragment<FragmentUserSettingsBinding>(
    R.layout.fragment_user_settings, FragmentUserSettingsBinding::bind
) {
    private val vm: SettingsViewModel by viewModels {
        val c = appContainer()
        viewModelFactory { SettingsViewModel(checkNotNull(c.session).id, c.settingsRepository, c.reminderScheduler) }
    }
    private var rendering = false
    private val pin by lazy { LocalPinRepository(requireContext()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val userId = settingsUserId() ?: return
        configureToolbar(binding.toolbar, "Cài đặt")
        binding.itemReminder.tvTitle.text = "Nhắc viết nhật ký"
        binding.itemReminder.root.setOnClickListener { rootNav().navigate(R.id.diaryReminderFragment) }
        binding.itemPermissions.tvTitle.text = "Quyền truy cập"
        binding.itemPermissions.root.setOnClickListener { rootNav().navigate(R.id.appPermissionsFragment) }
        binding.itemCategories.tvTitle.text = "Danh mục hoạt động"
        appContainer().categoryRepository.categories.asLiveData().observe(viewLifecycleOwner) { all ->
            val count = all.count { it.userId == userId }
            binding.itemCategories.tvSubtitle.text = if (count > 0) "$count danh mục · biểu tượng và màu của bạn"
            else "Thêm, sửa và chọn danh mục của bạn"
        }
        binding.itemCategories.root.setOnClickListener {
            if (rootNav().currentDestination?.id == R.id.settingsFragment)
                rootNav().navigate(R.id.activityCategoryListFragment)
        }
        binding.itemSecurity.tvTitle.text = "Khóa ứng dụng & quyền riêng tư"
        binding.itemSecurity.root.setOnClickListener { rootNav().navigate(R.id.securitySettingsFragment) }
        binding.itemSecurity.tvSubtitle.text = if (pin.hasPin())
            "Đã thiết lập mã PIN" else "Chưa thiết lập mã PIN"
        binding.itemData.tvTitle.text = "Dữ liệu & sao lưu"
        binding.itemData.tvSubtitle.text = "Sao lưu, khôi phục và thùng rác"
        binding.itemData.root.setOnClickListener { rootNav().navigate(R.id.dataManagementFragment) }
        binding.itemAbout.tvTitle.text = "Giới thiệu ứng dụng"
        binding.itemAbout.tvSubtitle.text = "Một ngày của bạn. Một nơi để nhớ."
        binding.itemAbout.root.setOnClickListener { rootNav().navigate(R.id.aboutFragment) }
        listOf(binding.itemReminder, binding.itemPermissions, binding.itemCategories, binding.itemSecurity,
            binding.itemData, binding.itemAbout).forEach { it.root.setBackgroundResource(R.drawable.bg_nks_card_line) }
        binding.switchGps.setOnCheckedChangeListener { _, checked -> if (!rendering) vm.saveGps(checked) }
        vm.settings.observe(viewLifecycleOwner) { value ->
            rendering = true
            binding.switchGps.isChecked = value.gpsDefault
            rendering = false
            binding.itemReminder.tvSubtitle.text = when {
                !value.reminderEnabled -> "Đang tắt · chọn giờ phù hợp với bạn"
                !DiaryNotifications.allowed(requireContext()) -> "Đã lưu giờ · chờ cấp quyền thông báo"
                else -> "Mỗi ngày, khoảng ${ReminderTime.display(value.reminderHour, value.reminderMinute)}"
            }
        }
        vm.busy.observe(viewLifecycleOwner) { binding.switchGps.isEnabled = !it }
        vm.error.observe(viewLifecycleOwner) { error ->
            if (error != null) { vm.clearError(); showNksDialog("Cài đặt chưa hoàn tất", error) }
        }
    }

    override fun onResume() {
        super.onResume()
        if (view == null || appContainer().session == null) return
        configureToolbar(binding.toolbar, "Cài đặt")
        appContainer().reminderScheduler.refresh()
        vm.refresh()
        binding.itemSecurity.tvSubtitle.text = if (pin.hasPin())
            "Đã thiết lập mã PIN" else "Chưa thiết lập mã PIN"
        binding.itemPermissions.tvSubtitle.text = locationStatus() + " · " +
                if (DiaryNotifications.allowed(requireContext())) "Thông báo đã bật" else "Thông báo đang tắt"
    }
}
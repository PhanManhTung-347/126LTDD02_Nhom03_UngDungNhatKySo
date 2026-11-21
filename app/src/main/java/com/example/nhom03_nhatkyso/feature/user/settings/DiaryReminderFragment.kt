package com.example.nhom03_nhatkyso.feature.user.settings

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.reminder.DiaryNotifications
import com.example.nhom03_nhatkyso.core.reminder.ReminderTime
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserDiaryReminderBinding

class DiaryReminderFragment : BaseBindingFragment<FragmentUserDiaryReminderBinding>(
    R.layout.fragment_user_diary_reminder, FragmentUserDiaryReminderBinding::bind
) {
    private val vm: SettingsViewModel by viewModels {
        val c = appContainer()
        viewModelFactory { SettingsViewModel(checkNotNull(c.session).id, c.settingsRepository, c.reminderScheduler) }
    }
    private var hour = 21
    private var minute = 30
    private var enabled = false
    private var pendingSave = false
    private var permissionInFlight = false
    private val askNotification = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionInFlight = false
        val shouldSave = pendingSave
        pendingSave = false
        if (shouldSave && appContainer().session != null) {
            // Lưu lựa chọn kể cả khi bị từ chối; UI giải thích lịch đang chờ quyền.
            vm.saveReminder(enabled, hour, minute)
        }
        if (view != null && appContainer().session != null) render()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        settingsUserId() ?: return
        val value = checkNotNull(vm.settings.value)
        hour = savedInstanceState?.getInt("draft.hour") ?: value.reminderHour
        minute = savedInstanceState?.getInt("draft.minute") ?: value.reminderMinute
        enabled = savedInstanceState?.getBoolean("draft.enabled") ?: value.reminderEnabled
        pendingSave = savedInstanceState?.getBoolean("pendingSave") ?: false
        permissionInFlight = savedInstanceState?.getBoolean("permissionInFlight") ?: false
        configureToolbar(binding.toolbar, "Nhắc viết nhật ký")
        listenNksDialog("reminder.saved") { findNavController().popBackStack() }
        listenNksDialog("reminder.discard") { findNavController().popBackStack() }
        childFragmentManager.setFragmentResultListener(ReminderTimeDialog.RESULT_KEY, viewLifecycleOwner) { _, result ->
            hour = result.getInt("hour"); minute = result.getInt("minute"); render()
        }
        binding.switchReminder.isChecked = enabled
        binding.switchReminder.setOnCheckedChangeListener { _, checked -> enabled = checked; render() }
        binding.btnPickTime.setOnClickListener {
            if (!childFragmentManager.isStateSaved && childFragmentManager.findFragmentByTag("reminder.picker") == null) {
                ReminderTimeDialog().apply { arguments = bundleOf("hour" to hour, "minute" to minute) }
                    .show(childFragmentManager, "reminder.picker")
            }
        }
        listOf(binding.btnTime20 to (20 to 0), binding.btnTime2130 to (21 to 30), binding.btnTime22 to (22 to 0))
            .forEach { (button, time) -> button.setOnClickListener { hour = time.first; minute = time.second; render() } }
        binding.itemPermission.root.setOnClickListener { rootNav().navigate(R.id.appPermissionsFragment) }
        binding.btnTest.setOnClickListener {
            if (DiaryNotifications.show(requireContext(), preview = true))
                showNksDialog("Đã gửi thông báo thử", "Kéo thanh thông báo xuống để xem. Thao tác này không lưu giờ nhắc và không bật nhắc hằng ngày.", NksDialogTone.SUCCESS)
            else showNksDialog("Chưa gửi được thông báo", "Hãy mở mục Quyền thông báo và bật thông báo cho Nhật ký số.", NksDialogTone.WARNING)
        }
        binding.btnSave.setOnClickListener {
            if (permissionInFlight || vm.busy.value == true) return@setOnClickListener
            if (enabled && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(requireContext(),
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                pendingSave = true; permissionInFlight = true; render()
                askNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else vm.saveReminder(enabled, hour, minute)
        }
        vm.busy.observe(viewLifecycleOwner) { render() }
        vm.error.observe(viewLifecycleOwner) { error ->
            if (error != null) { vm.clearError(); showNksDialog("Lưu cài đặt", error, NksDialogTone.WARNING) }
        }
        vm.saved.observe(viewLifecycleOwner) { saved ->
            if (saved) {
                vm.consumeSaved()
                val waiting = enabled && !DiaryNotifications.allowed(requireContext())
                showNksDialog("Đã lưu cài đặt", when {
                    !enabled -> "Đã tắt nhắc viết nhật ký."
                    waiting -> "Đã lưu giờ ${ReminderTime.display(hour, minute)}. Lời nhắc đang tạm ngừng vì thông báo chưa được cho phép. Bạn có thể bật trong mục Quyền truy cập."
                    else -> "Bạn sẽ nhận lời nhắc mỗi ngày, khoảng ${ReminderTime.display(hour, minute)}. Android có thể gửi trễ khi tiết kiệm pin."
                }, if (waiting) NksDialogTone.WARNING else NksDialogTone.SUCCESS,
                    confirmText = "Xong", requestKey = "reminder.saved")
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val saved = vm.settings.value ?: return
                if (vm.busy.value == true || permissionInFlight) {
                    Toast.makeText(requireContext(), "Đang xử lý, vui lòng chờ.", Toast.LENGTH_SHORT).show()
                } else if (saved.reminderEnabled != enabled || saved.reminderHour != hour || saved.reminderMinute != minute) {
                    showNksDialog("Bỏ thay đổi lời nhắc?", "Giờ nhắc và lựa chọn vừa chỉnh chưa được lưu.",
                        NksDialogTone.DANGER, "Bỏ thay đổi", "Tiếp tục chỉnh", "reminder.discard")
                } else findNavController().popBackStack()
            }
        })
        render()
    }

    private fun render() {
        if (view == null) return
        val editable = vm.busy.value != true && !permissionInFlight
        binding.switchReminder.isEnabled = editable
        binding.btnPickTime.isEnabled = editable
        binding.btnSave.isEnabled = editable
        binding.btnTest.isEnabled = editable
        binding.tvTime.text = ReminderTime.display(hour, minute)
        binding.itemPermission.tvTitle.text = "Quyền thông báo"
        binding.itemPermission.tvSubtitle.text = reminderPermissionText()
        binding.itemPermission.root.setBackgroundResource(R.drawable.bg_nks_card_line)
        val saved = vm.settings.value
        val dirty = saved?.let { it.reminderEnabled != enabled || it.reminderHour != hour || it.reminderMinute != minute } ?: false
        val next = appContainer().settingsRepository.nextReminderAt()
        binding.tvStatus.text = when {
            dirty -> "Bạn có thay đổi chưa lưu."
            !enabled -> "Lời nhắc hiện đang tắt."
            !DiaryNotifications.allowed(requireContext()) -> "Đã lưu lựa chọn · đang chờ quyền thông báo."
            next > 0 -> "Lần kế tiếp dự kiến: ${DateUtils.format(next, "dd/MM · HH:mm")}."
            else -> "Chưa đặt được lịch. Hãy thử lưu lại."
        }
        listOf(binding.btnTime20 to (20 to 0), binding.btnTime2130 to (21 to 30), binding.btnTime22 to (22 to 0))
            .forEach { (button, time) ->
                val selected = time.first == hour && time.second == minute
                button.isEnabled = editable
                button.isSelected = selected
                button.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
                    if (selected) R.color.nks_navy else R.color.nks_soft))
                button.setTextColor(ContextCompat.getColor(requireContext(), if (selected) R.color.nks_white else R.color.nks_secondary))
            }
    }

    override fun onResume() {
        super.onResume()
        if (view == null || appContainer().session == null) return
        configureToolbar(binding.toolbar, "Nhắc viết nhật ký")
        appContainer().reminderScheduler.refresh()
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("draft.hour", hour); outState.putInt("draft.minute", minute)
        outState.putBoolean("draft.enabled", enabled); outState.putBoolean("pendingSave", pendingSave)
        outState.putBoolean("permissionInFlight", permissionInFlight)
        super.onSaveInstanceState(outState)
    }
}
package com.example.nhom03_nhatkyso.feature.user.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.reminder.DiaryNotifications
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.databinding.FragmentUserAppPermissionsBinding

class AppPermissionsFragment : BaseBindingFragment<FragmentUserAppPermissionsBinding>(
    R.layout.fragment_user_app_permissions, FragmentUserAppPermissionsBinding::bind
) {
    private val requestLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (view != null) {
            render()
            if (!hasLocation()) showNksDialog("Chưa cấp quyền vị trí", "Bạn vẫn có thể viết nhật ký và lưu khoảnh khắc. Khi muốn ghi hành trình, hãy bật quyền vị trí trong Cài đặt ứng dụng.", NksDialogTone.WARNING)
        }
    }
    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        appContainer().reminderScheduler.refresh()
        if (view != null) {
            render()
            if (!DiaryNotifications.allowed(requireContext())) showNksDialog("Thông báo đang tắt",
                "Giờ nhắc đã lưu vẫn được giữ. Bạn có thể mở lại mục Thông báo để bật quyền trong Cài đặt của thiết bị.", NksDialogTone.WARNING)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        settingsUserId() ?: return
        configureToolbar(binding.toolbar, "Quyền truy cập")
        binding.itemLocation.tvTitle.text = "Vị trí"
        binding.itemGps.tvTitle.text = "Dịch vụ vị trí trên thiết bị"
        binding.itemPhotos.tvTitle.text = "Ảnh và máy ảnh"
        binding.itemPhotos.tvSubtitle.text = "Chỉ dùng những ảnh bạn chọn hoặc chụp"
        binding.itemNotifications.tvTitle.text = "Thông báo nhắc nhật ký"
        listOf(binding.itemLocation, binding.itemGps, binding.itemPhotos, binding.itemNotifications)
            .forEach { it.root.setBackgroundResource(R.drawable.bg_nks_card_line) }
        val asked = requireContext().getSharedPreferences("nks_permission_requests", Context.MODE_PRIVATE)
        binding.itemLocation.root.setOnClickListener {
            val previouslyAsked = asked.getBoolean("location", false)
            val rationale = shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) ||
                    shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (hasLocation() || (previouslyAsked && !rationale)) openSystemSettings()
            else {
                asked.edit().putBoolean("location", true).apply()
                requestLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        }
        binding.itemGps.root.setOnClickListener {
            try { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
            catch (_: android.content.ActivityNotFoundException) { openSystemSettings() }
        }
        binding.itemPhotos.root.setOnClickListener {
            showNksDialog("Bạn chọn ảnh muốn lưu", "Khi đính kèm ảnh, bạn chọn những ảnh muốn đưa vào nhật ký. " +
                    "Khi chụp ảnh, ứng dụng mở máy ảnh của thiết bị. Bạn không cần bật quyền truy cập toàn bộ thư viện ảnh ở màn này.")
        }
        binding.itemNotifications.root.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(requireContext(),
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                val previouslyAsked = asked.getBoolean("notifications", false)
                if (previouslyAsked && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
                    openSystemSettings(notifications = true)
                else {
                    asked.edit().putBoolean("notifications", true).apply()
                    requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else openSystemSettings(notifications = true)
        }
        binding.btnDone.setOnClickListener { findNavController().popBackStack() }
        render()
    }

    private fun hasLocation(): Boolean = ContextCompat.checkSelfPermission(requireContext(),
        Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun render() {
        binding.itemLocation.tvSubtitle.text = locationStatus()
        val manager = requireContext().getSystemService(LocationManager::class.java)
        binding.itemGps.tvSubtitle.text = if (LocationManagerCompat.isLocationEnabled(manager))
            "Đang bật · chạm để quản lý" else "Đang tắt · bật để ghi hành trình"
        binding.itemNotifications.tvSubtitle.text = reminderPermissionText()
    }

    override fun onResume() {
        super.onResume()
        if (view == null || appContainer().session == null) return
        configureToolbar(binding.toolbar, "Quyền truy cập")
        appContainer().reminderScheduler.refresh()
        render()
    }
}
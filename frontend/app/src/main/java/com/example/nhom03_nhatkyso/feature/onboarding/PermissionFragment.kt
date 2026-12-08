package com.example.nhom03_nhatkyso.feature.onboarding

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.databinding.FragmentOnboardingPermissionBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class PermissionFragment : BaseBindingFragment<FragmentOnboardingPermissionBinding>(
    R.layout.fragment_onboarding_permission, FragmentOnboardingPermissionBinding::bind
) {
    private val requestPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (view != null) renderPermissions()
    }
    private fun granted(p: String) = ContextCompat.checkSelfPermission(requireContext(), p) == PackageManager.PERMISSION_GRANTED
    private fun locationGranted() = granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configureToolbar(binding.toolbar, getString(R.string.permission))
        binding.btnLocation.setOnClickListener {
            requestOrSettings(locationGranted(), arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        binding.btnCamera.setOnClickListener { requestOrSettings(granted(Manifest.permission.CAMERA), arrayOf(Manifest.permission.CAMERA)) }
        binding.btnNotifications.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) requestOrSettings(granted(Manifest.permission.POST_NOTIFICATIONS), arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            else openAppSettings()
        }
        binding.btnLater.setOnClickListener { findNavController().navigate(R.id.loginFragment) }
        binding.btnContinue.setOnClickListener { findNavController().navigate(R.id.loginFragment) }
        renderPermissions()
    }
    override fun onResume() {
        super.onResume()
        if (view != null) renderPermissions()
    }
    private fun requestOrSettings(isGranted: Boolean, permissions: Array<String>) {
        if (isGranted) {
            MaterialAlertDialogBuilder(requireContext()).setTitle("Quyền đang được cấp")
                .setMessage("Android quản lý việc thu hồi quyền trong Cài đặt ứng dụng.")
                .setNegativeButton("Hủy", null).setPositiveButton("Mở cài đặt") { _, _ -> openAppSettings() }.show()
        } else requestPermissions.launch(permissions)
    }
    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${requireContext().packageName}")))
    }
    private fun renderPermissions() {
        val notificationsGranted = if (Build.VERSION.SDK_INT >= 33) granted(Manifest.permission.POST_NOTIFICATIONS)
            else androidx.core.app.NotificationManagerCompat.from(requireContext()).areNotificationsEnabled()
        listOf(binding.btnLocation to locationGranted(), binding.btnCamera to granted(Manifest.permission.CAMERA),
            binding.btnNotifications to notificationsGranted).forEach { (button, on) ->
            button.isSelected = on
            ViewCompat.setStateDescription(button, if (on) "Đã cấp quyền" else "Chưa cấp quyền")
        }
    }
}

package com.example.nhom03_nhatkyso.feature.user.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import androidx.fragment.app.Fragment
import com.example.nhom03_nhatkyso.core.reminder.DiaryNotifications
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.showNksDialog
import com.example.nhom03_nhatkyso.core.ui.userSessionOrLogin

internal fun Fragment.settingsUserId(): String? = userSessionOrLogin()?.id

internal fun Fragment.locationStatus(): String = when {
    ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED -> "Đã cấp · vị trí chính xác"
    ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED -> "Đã cấp · vị trí gần đúng"
    else -> "Chưa cấp quyền vị trí"
}

internal fun Fragment.openSystemSettings(notifications: Boolean = false) {
    val context = requireContext()
    val intent = if (notifications && Build.VERSION.SDK_INT >= 26) {
        Intent(if (NotificationManagerCompat.from(context).areNotificationsEnabled())
            Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, DiaryNotifications.CHANNEL_ID)
    } else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    try { startActivity(intent) }
    catch (_: android.content.ActivityNotFoundException) {
        try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
        catch (_: android.content.ActivityNotFoundException) {
            showNksDialog("Mở Cài đặt trên thiết bị", "Vào Cài đặt → Ứng dụng → Nhật ký số để kiểm tra quyền truy cập.")
        }
    }
}

internal fun Fragment.reminderPermissionText(): String =
    if (DiaryNotifications.allowed(requireContext())) "Đã cho phép thông báo nhắc nhật ký"
    else "Đang tắt quyền thông báo hoặc kênh nhắc nhật ký"
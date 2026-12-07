package com.example.nhom03_nhatkyso.feature.admin.pages

import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.feature.admin.AdminColors
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AdminDashboardFragment :
    AdminPageFragment(R.layout.fragment_admin_dashboard) {

    override val needsData = false

    override fun render(snapshot: AdminSnapshot?) {
        loadOverview()
    }

    private fun loadOverview() {
        val application =
            requireActivity().application as NhatKySoApplication
        val container = application.container
        val session = container.session

        content.removeAllViews()

        if (session?.role != UserRole.ADMIN) {
            ui.heading(
                content,
                "Phiên quản trị chưa sẵn sàng",
                "Hãy đăng nhập Admin và xác thực OTP."
            )
            return
        }

        ui.heading(content, "Tổng quan", "Đang tải số liệu từ máy chủ…")

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = vm.overview(session.id)

                val users = result.getInt("users")
                val locked = result.getInt("locked")
                val devices = result.getInt("devices")
                val readyToday = result.getInt("readyToday")
                val failedToday = result.getInt("failedToday")
                val mediaBytes = result.getLong("mediaBytes")
                val mediaSize = String.format(
                    Locale.forLanguageTag("vi-VN"),
                    "%.2f MiB",
                    mediaBytes / (1024.0 * 1024.0)
                )

                content.removeAllViews()
                ui.heading(content, "Tổng quan", "Số liệu từ máy chủ")

                ui.pair(
                    content,
                    Triple(users.toString(), "Tài khoản người dùng", AdminColors.navy),
                    Triple(locked.toString(), "Tài khoản bị khóa", AdminColors.amber)
                )

                ui.pair(
                    content,
                    Triple(devices.toString(), "Phiên thiết bị còn hiệu lực", AdminColors.violet),
                    Triple(mediaSize, "Dung lượng ảnh", AdminColors.green)
                )

                ui.hero(
                    content,
                    "Sao lưu hôm nay",
                    "$readyToday bản thành công · $failedToday bản lỗi"
                )

                ui.action(content, "Tải lại") { loadOverview() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                content.removeAllViews()
                ui.heading(
                    content,
                    "Chưa tải được tổng quan",
                    error.message ?: "Hãy thử lại."
                )
                ui.action(content, "Thử lại") { loadOverview() }
            }
        }
    }
}
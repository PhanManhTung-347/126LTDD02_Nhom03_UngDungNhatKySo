package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.auth.SessionNavigator
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.feature.admin.AdminColors
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class AdminSystemFragment : AdminPageFragment(R.layout.fragment_admin_system) {

    override val needsData = false

    override fun render(snapshot: AdminSnapshot?) {
        content.removeAllViews()

        val activity = requireActivity()
        val container = (activity.application as NhatKySoApplication).container
        val session = container.session

        if (session == null || session.role != UserRole.ADMIN) {
            ui.add(content, ui.text("Hãy đăng nhập lại bằng tài khoản quản trị."), 0)
            ui.action(content, "Về trang đăng nhập") {
                SessionNavigator.logout(activity)
            }
            return
        }

        val account = ui.card(content)
        ui.heading(
            account,
            session.displayName.ifBlank { "Quản trị viên" },
            session.email
        )
        ui.badge(account, "Quản trị viên")

        ui.item(content, "Cấu hình sao lưu", "Hạn mức, thời gian lưu và ngưỡng cảnh báo") {
            vm.go("config")
        }

        ui.item(content, "Nhật ký quản trị", "Tra cứu các thao tác trên máy chủ") {
            vm.go("audit")
        }

        ui.item(content, "Đổi mật khẩu", "Cập nhật mật khẩu tài khoản đang đăng nhập") {
            vm.go("password")
        }

        ui.action(content, "Đăng xuất", AdminColors.red) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Đăng xuất tài khoản quản trị?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Đăng xuất") { _, _ ->
                    SessionNavigator.logout(activity)
                }
                .show()
        }
    }
}
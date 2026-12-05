package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.core.validation.*

import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminRecoverFragment : AdminPageFragment(R.layout.fragment_admin_recover) {
    override val needsData = false
    override fun render(snapshot: AdminSnapshot?) {
        content.removeAllViews()
        val card = ui.card(content)
        val next = ui.field(card, "Mật khẩu mới", password = true)
        val repeat = ui.field(card, "Nhập lại mật khẩu mới", password = true)
        val code = ui.field(card, "OTP demo ${DemoAdminAuth.OTP}", number = true)
        ValidationUi.watchEdit(next) { NksValidation.newPassword(it, admin = true) }
        ValidationUi.watchEdit(repeat) { NksValidation.confirmation(next.text.toString(), it) }
        ValidationUi.watchEdit(code, NksValidation::otp)
        ui.action(card, "Đặt lại mật khẩu") {
            if (!ValidationUi.showEdits(next to NksValidation.newPassword(next.text.toString(), admin = true),
                    repeat to NksValidation.confirmation(next.text.toString(), repeat.text.toString()),
                    code to NksValidation.otp(code.text.toString()))) return@action
            vm.changePassword("", next.text.toString(), repeat.text.toString(), code.text.toString(), true)
        }
        ui.add(content, ui.text("Đây là khôi phục cục bộ để trình diễn. Khi nối backend, thay bằng luồng email/token do máy chủ xác minh.",
            12f, AdminColors.secondary), 16)
        ui.action(content, "Quay lại đăng nhập", AdminColors.secondary) { vm.go("login", true) }
    }
}
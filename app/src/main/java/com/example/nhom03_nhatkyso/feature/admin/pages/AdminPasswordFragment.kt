package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.core.validation.*

import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminPasswordFragment : AdminPageFragment(R.layout.fragment_admin_password) {
    override fun render(snapshot: AdminSnapshot?) {
        content.removeAllViews()
        val card = ui.card(content)
        val current = ui.field(card, "Mật khẩu hiện tại", password = true)
        val next = ui.field(card, "Mật khẩu mới", password = true)
        val repeat = ui.field(card, "Nhập lại mật khẩu", password = true)
        val otp = ui.field(card, "OTP demo ${DemoAdminAuth.OTP}", number = true)
        ValidationUi.watchEdit(next) { NksValidation.newPassword(it, admin = true) }
        ValidationUi.watchEdit(repeat) { NksValidation.confirmation(next.text.toString(), it) }
        ValidationUi.watchEdit(otp, NksValidation::otp)
        ui.action(card, "Lưu mật khẩu mới") {
            if (!ValidationUi.showEdits(next to NksValidation.newPassword(next.text.toString(), admin = true),
                    repeat to NksValidation.confirmation(next.text.toString(), repeat.text.toString()),
                    otp to NksValidation.otp(otp.text.toString()))) return@action
            vm.changePassword(current.text.toString(), next.text.toString(),
                repeat.text.toString(), otp.text.toString(), false)
        }
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Sau khi đổi sẽ đăng xuất", 13f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Mật khẩu 12–128 ký tự, có hoa, thường, số và ký tự đặc biệt.",
            12f, AdminColors.secondary))
    }
}
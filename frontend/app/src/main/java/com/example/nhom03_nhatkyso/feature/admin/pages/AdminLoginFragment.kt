package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.core.validation.*

import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminLoginFragment : AdminPageFragment(R.layout.fragment_admin_login) {
    override val needsData = false
    override fun render(snapshot: AdminSnapshot?) {
        content.removeAllViews()
        ui.badge(content, "NHẬT KÝ SỐ · ADMIN")
        ui.add(content, ui.text("Chào mừng trở lại.", 34f, AdminColors.navy, true), 16)
        ui.add(content, ui.text("Một không gian gọn gàng để quản lý tài khoản, sao lưu và vận hành.", 15f, AdminColors.secondary), 12)
        val card = ui.card(content)
        val email = ui.field(card, "Email quản trị", DemoAdminAuth.EMAIL)
        val password = ui.field(card, "Mật khẩu", password = true)
        ValidationUi.watchEdit(email, NksValidation::email)
        ValidationUi.watchEdit(password, NksValidation::loginPassword)
        ui.action(card, "Đăng nhập") {
            if (ValidationUi.showEdits(email to NksValidation.email(email.text.toString()),
                    password to NksValidation.loginPassword(password.text.toString())))
                vm.login(email.text.toString(), password.text.toString())
        }
        ui.action(content, "Quên mật khẩu?", AdminColors.secondary) { vm.go("recover") }
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Dữ liệu cá nhân được tôn trọng", 14f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Admin chỉ quản lý tài khoản và metadata sao lưu. Nội dung nhật ký thuộc về người dùng.", 12f, AdminColors.secondary))
        ui.add(content, ui.text("Demo: ${DemoAdminAuth.EMAIL} · mật khẩu ban đầu ${DemoAdminAuth.INITIAL_PASSWORD}",
            12f, AdminColors.secondary), 16)
    }
}
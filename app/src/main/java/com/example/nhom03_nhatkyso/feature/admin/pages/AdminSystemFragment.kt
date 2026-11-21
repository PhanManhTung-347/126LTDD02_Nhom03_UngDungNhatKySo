package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminSystemFragment : AdminPageFragment(R.layout.fragment_admin_system) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        content.removeAllViews()
        val admin = ui.hero(content, "Không gian quản trị", DemoAdminAuth.EMAIL)
        ui.add(admin, ui.text("Xác thực bằng mã demo · ${DemoAdminAuth.OTP}", 12f, android.graphics.Color.WHITE))
        ui.add(content, ui.text("Vận hành & bảo mật", 18f, AdminColors.navy, true), 20)
        ui.item(content, "Cấu hình sao lưu",
            "${s.config.quotaMb} MB/tài khoản · ${s.config.maxVersions} phiên bản") { vm.go("config") }
        ui.item(content, "Nhật ký quản trị", "${s.audits.size} bản ghi · các thao tác quan trọng") { vm.go("audit") }
        ui.item(content, "Đổi mật khẩu", "Bảo vệ tài khoản quản trị demo") { vm.go("password") }
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Trạng thái dịch vụ", 14f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Dữ liệu cục bộ đang hoạt động · chưa nối backend.",
            12f, AdminColors.secondary))
        ui.action(content, "Khôi phục dữ liệu mẫu", AdminColors.amber) {
            host.confirm("reset", "", "Khôi phục bộ demo?",
                "Chỉ thay dữ liệu admin mẫu, giữ nguyên dữ liệu USER và mật khẩu demo đã đổi.",
                danger = true, confirm = "Khôi phục")
        }
        ui.action(content, "Đăng xuất admin", AdminColors.soft) {
            host.confirm("logout", "", "Đăng xuất admin?",
                "Bạn có thể đăng nhập lại hoặc bấm Về USER.",
                danger = true, confirm = "Đăng xuất")
        }.setTextColor(AdminColors.navy)
    }
}
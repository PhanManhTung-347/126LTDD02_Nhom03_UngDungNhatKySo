package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminUserDetailFragment : AdminPageFragment(R.layout.fragment_admin_user_detail) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        val id = vm.route.value.orEmpty().substringAfter('/', "")
        val u = s.users.firstOrNull { it.id == id } ?: return showMissing()
        content.removeAllViews()
        val card = ui.card(content)
        ui.add(card, ui.text(u.name, 18f, AdminColors.navy, true), 0)
        ui.add(card, ui.text(u.email, 14f, AdminColors.secondary))
        ui.badge(card, if (u.locked) "Đã khóa" else "Đang hoạt động",
            if (u.locked) AdminColors.red else AdminColors.green)
        ui.add(card, ui.text("Mã: ${u.id}\nĐăng ký: ${AdminDates.format(u.joinedAt)}\nGần nhất: ${AdminDates.format(u.lastSeen)}",
            13f, AdminColors.secondary))
        if (u.locked) ui.add(card, ui.text("Lý do: ${u.lockReason}", 13f, AdminColors.red))
        val device = s.devices.firstOrNull { it.userId == id }
        if (device != null) ui.item(content, "Thiết bị liên kết", "${device.model} · ${device.id}") {
            vm.go("device/${device.id}")
        }
        val latest = s.backups.filter { it.userId == id && it.status == BackupStatus.VALID }
            .maxByOrNull { it.createdAt }
        if (latest != null) ui.item(content, "Bản sao lưu gần nhất",
            "${AdminDates.format(latest.createdAt)} · ${latest.sizeMb} MB") { vm.go("backup/${latest.id}") }
        ui.item(content, "Lịch sử sao lưu", "Xem tất cả phiên bản của tài khoản") { vm.go("history/$id") }
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Quyền của quản trị viên", 14f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Chỉ quản lý metadata; không sửa hoặc đọc nhật ký cá nhân.", 12f, AdminColors.secondary))
        ui.action(content, if (u.locked) "Mở khóa tài khoản" else "Khóa tài khoản",
            if (u.locked) AdminColors.green else AdminColors.red) {
            host.confirm(if (u.locked) "unlock" else "lock", u.id,
                if (u.locked) "Mở khóa ${u.name}?" else "Khóa ${u.name}?",
                "Chỉ đổi trạng thái trong bộ demo. Dữ liệu USER không bị xóa.",
                danger = !u.locked, hint = if (u.locked) "" else "Lý do khóa (5–300 ký tự)",
                confirm = if (u.locked) "Mở khóa" else "Xác nhận khóa")
        }
    }
}
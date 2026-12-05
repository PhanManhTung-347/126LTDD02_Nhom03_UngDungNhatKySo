package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminBackupDetailFragment : AdminPageFragment(R.layout.fragment_admin_backup_detail) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        val id = vm.route.value.orEmpty().substringAfter('/', "")
        val b = s.backups.firstOrNull { it.id == id } ?: return showMissing()
        content.removeAllViews()
        val card = ui.card(content)
        ui.add(card, ui.text(if (b.status == BackupStatus.VALID) "Bản sao lưu hợp lệ" else "Không hoàn tất sao lưu",
            18f, AdminColors.navy, true), 0)
        ui.add(card, ui.text("${s.users.firstOrNull { it.id == b.userId }?.name ?: b.userId} · ${b.userId}",
            13f, AdminColors.secondary))
        ui.badge(card, if (b.status == BackupStatus.VALID) "Hợp lệ" else "Thất bại",
            if (b.status == BackupStatus.VALID) AdminColors.green else AdminColors.red)
        ui.add(card, ui.text("Mã: ${b.id}\nThời điểm: ${AdminDates.format(b.createdAt)}\nDung lượng: ${b.sizeMb} MB\nLần thử: ${b.attempts}/3",
            13f, AdminColors.secondary))
        if (b.status == BackupStatus.FAILED) {
            ui.add(card, ui.text("Nguyên nhân: ${b.error}", 13f, AdminColors.red))
            val prior = s.backups.filter {
                it.userId == b.userId && it.status == BackupStatus.VALID
            }.maxByOrNull { it.createdAt }
            if (prior != null) {
                val note = ui.card(content, AdminColors.soft)
                ui.add(note, ui.text("Bản trước vẫn còn", 14f, AdminColors.navy, true), 0)
                ui.add(note, ui.text("${AdminDates.format(prior.createdAt)} · ${prior.sizeMb} MB.",
                    12f, AdminColors.secondary))
            }
            ui.action(content, "Yêu cầu thử lại", AdminColors.navy) {
                host.confirm("retry", b.id, "Thử lại sao lưu?",
                    "Ghi nhận một lần thử trong bộ dữ liệu demo. Bản hợp lệ cũ vẫn được giữ.",
                    confirm = "Thử lại")
            }.isEnabled = b.attempts < 3
            if (prior != null) ui.action(content, "Xem bản hợp lệ gần nhất", AdminColors.soft) {
                vm.go("backup/${prior.id}")
            }.setTextColor(AdminColors.navy)
        } else {
            if (AdminRules.canDelete(s, b)) {
                ui.action(content, "Xóa phiên bản cũ", AdminColors.red) {
                    host.confirm("delete", b.id, "Xóa bản sao lưu cũ?",
                        "Bản hợp lệ mới hơn vẫn được giữ.", danger = true, confirm = "Xóa phiên bản")
                }
            } else ui.badge(content, "Bản hợp lệ mới nhất · được bảo vệ")
        }
        ui.item(content, "Các phiên bản cùng tài khoản", "Xem lịch sử trước khi thao tác") {
            vm.go("history/${b.userId}")
        }
    }
}
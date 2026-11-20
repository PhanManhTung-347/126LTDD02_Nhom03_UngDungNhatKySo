package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminHistoryFragment : AdminPageFragment(R.layout.fragment_admin_history) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        val userId = vm.route.value.orEmpty().substringAfter('/', "")
        content.removeAllViews()
        ui.add(content, ui.text(s.users.firstOrNull { it.id == userId }?.name ?: userId,
            17f, AdminColors.navy, true), 0)
        val backups = s.backups.filter { it.userId == userId }.sortedByDescending { it.createdAt }
        if (backups.isEmpty()) ui.add(content, ui.text("Chưa có bản sao lưu cho tài khoản này."))
        backups.forEach { b ->
            ui.item(content, b.id,
                "${AdminDates.format(b.createdAt)} · ${b.sizeMb} MB · ${if (b.status == BackupStatus.VALID) "Hợp lệ" else "Thất bại"}") {
                vm.go("backup/${b.id}")
            }
        }
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Lịch sử chỉ chứa metadata", 13f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Admin không mở nội dung nhật ký hay ảnh đã sao lưu.", 12f, AdminColors.secondary))
    }
}
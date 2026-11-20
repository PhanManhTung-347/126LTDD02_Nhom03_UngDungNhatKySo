package com.example.nhom03_nhatkyso.feature.admin.pages

import android.widget.LinearLayout
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminBackupsFragment : AdminPageFragment(R.layout.fragment_admin_backups) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        content.removeAllViews()
        ui.heading(content, "An tâm với từng bản sao", "Bộ dữ liệu sao lưu mô phỏng")
        val hero = ui.hero(content, "${AdminRules.usedMb(s)} MB đã dùng",
            "Tổng dung lượng các bản hợp lệ trong bộ demo")
        ui.add(hero, ui.text("Hạn mức mỗi tài khoản: ${s.config.quotaMb} MB.", 12f, -1))
        val validBackups = s.backups.count { it.status == BackupStatus.VALID }
        ui.pair(content, Triple(validBackups.toString(), "Bản hợp lệ", AdminColors.navy),
            Triple(s.backups.count { it.status == BackupStatus.FAILED }.toString(),
                "Bản lỗi", AdminColors.red))
        val filters = ui.row()
        ui.add(content, filters, 16)
        val results = ui.column()
        ui.add(content, results, 0)
        fun show() {
            filters.removeAllViews(); results.removeAllViews()
            val selected = vm.draft("backupFilter", "Gần đây")
            listOf("Gần đây", "Lỗi").forEach { key ->
                filters.addView(ui.chip(key, selected == key) {
                    vm.draft("backupFilter", key, true); show()
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ui.dp(8) })
            }
            val backups = s.backups.filter {
                selected != "Lỗi" || it.status == BackupStatus.FAILED
            }.sortedByDescending { it.createdAt }
            if (backups.isEmpty()) ui.add(results, ui.text("Chưa có bản sao lưu ở bộ lọc này."))
            backups.forEach { b ->
                val name = s.users.firstOrNull { it.id == b.userId }?.name ?: b.userId
                ui.item(results, name, "${if (b.status == BackupStatus.VALID) "Thành công" else "Thất bại"} · ${AdminDates.format(b.createdAt)} · ${b.sizeMb} MB") {
                    vm.go("backup/${b.id}")
                }
            }
        }
        show()
        ui.item(content, "Chọn tài khoản để xem lịch sử", "Mở danh sách tài khoản và chọn người dùng") { vm.go("users", true) }
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Bản sao lưu mới nhất được bảo vệ", 13f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Chỉ cho phép xóa phiên bản cũ khi vẫn còn một bản hợp lệ mới hơn.",
            12f, AdminColors.secondary))
    }
}
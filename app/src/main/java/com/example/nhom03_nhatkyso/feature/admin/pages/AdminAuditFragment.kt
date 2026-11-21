package com.example.nhom03_nhatkyso.feature.admin.pages

import androidx.core.widget.doAfterTextChanged
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminAuditFragment : AdminPageFragment(R.layout.fragment_admin_audit) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        content.removeAllViews()
        val query = ui.field(content, "Tìm thao tác, đối tượng hoặc lý do", vm.draft("auditQuery"))
        val list = ui.column()
        ui.add(content, list)
        fun update() {
            list.removeAllViews()
            val q = query.text.toString().trim()
            val audits = s.audits.filter { "${it.action} ${it.target} ${it.detail}".contains(q, true) }
            if (audits.isEmpty()) ui.add(list, ui.text("Chưa có bản ghi phù hợp."))
            audits.forEach { a ->
                ui.item(list, a.action, "${a.target} · ${AdminDates.format(a.at)}") {
                    vm.go("auditDetail/${a.id}")
                }
            }
        }
        query.doAfterTextChanged { vm.draft("auditQuery", it.toString(), true); update() }
        update()
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Lịch sử chỉ đọc", 13f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Các lần khóa tài khoản, gỡ thiết bị, xóa sao lưu và đổi cấu hình được ghi nhận.",
            12f, AdminColors.secondary))
    }
}
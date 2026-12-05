package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminAuditDetailFragment : AdminPageFragment(R.layout.fragment_admin_audit_detail) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        val id = vm.route.value.orEmpty().substringAfter('/', "")
        val audit = s.audits.firstOrNull { it.id == id } ?: return showMissing()
        content.removeAllViews()
        val card = ui.card(content)
        ui.add(card, ui.text(audit.action, 18f, AdminColors.navy, true), 0)
        ui.add(card, ui.text("${AdminDates.format(audit.at)}\nNgười thực hiện: ${audit.actor}\nĐối tượng: ${audit.target}\nMã sự kiện: ${audit.id}",
            13f, AdminColors.secondary))
        ui.add(card, ui.text(audit.detail, 14f, AdminColors.ink))
    }
}
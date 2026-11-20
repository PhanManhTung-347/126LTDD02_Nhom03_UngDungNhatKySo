package com.example.nhom03_nhatkyso.feature.admin.pages

import android.widget.LinearLayout
import androidx.core.widget.doAfterTextChanged
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminUsersFragment : AdminPageFragment(R.layout.fragment_admin_users) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        content.removeAllViews()
        ui.heading(content, "Kết nối được quản lý", "${s.users.size} tài khoản · ${s.devices.size} thiết bị liên kết")
        val query = ui.field(content, "Tên, email hoặc mã", vm.draft("userQuery"))
        val filters = ui.row()
        ui.add(content, filters)
        val list = ui.column()
        ui.add(content, list, 0)
        fun update() {
            filters.removeAllViews(); list.removeAllViews()
            val selected = vm.draft("userFilter", "Tất cả")
            listOf("Tất cả", "Đang hoạt động", "Đã khóa").forEach { label ->
                filters.addView(ui.chip(label, selected == label) {
                    vm.draft("userFilter", label, true); update()
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ui.dp(6) })
            }
            val q = query.text.toString().trim()
            val users = s.users.filter { u ->
                (q.isBlank() || listOf(u.id, u.name, u.email).any { it.contains(q, true) }) &&
                        (selected == "Tất cả" || (selected == "Đã khóa") == u.locked)
            }
            ui.add(list, ui.text("${users.size} tài khoản · ${if (q.isBlank()) "Gần đây" else "Kết quả tìm kiếm"}",
                12f, AdminColors.secondary), 16)
            users.forEach { u ->
                ui.item(list, u.name, "${u.email} · ${if (u.locked) "Đã khóa" else "Đang hoạt động"}") {
                    vm.go("user/${u.id}")
                }
            }
            if (users.isEmpty()) ui.add(list, ui.text("Không có tài khoản phù hợp."))
        }
        query.doAfterTextChanged { vm.draft("userQuery", it.toString(), true); update() }
        update()
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Liên kết một thiết bị", 14f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Gỡ thiết bị cũ trước khi liên kết máy mới. Bản sao lưu cloud vẫn được giữ lại.",
            12f, AdminColors.secondary))
    }
}
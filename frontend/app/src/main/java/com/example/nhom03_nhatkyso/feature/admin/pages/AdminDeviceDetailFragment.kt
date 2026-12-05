package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminDeviceDetailFragment : AdminPageFragment(R.layout.fragment_admin_device_detail) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        val id = vm.route.value.orEmpty().substringAfter('/', "")
        val device = s.devices.firstOrNull { it.id == id }
        if (device == null) {
            content.removeAllViews()
            ui.heading(content, "Đã gỡ liên kết", "Thiết bị này không còn nằm trong danh sách của tài khoản.")
            return
        }
        content.removeAllViews()
        val card = ui.card(content)
        ui.add(card, ui.text(device.model, 18f, AdminColors.navy, true), 0)
        ui.add(card, ui.text("Mã thiết bị: ${device.id}\nTài khoản: ${device.userId}\nLiên kết: ${AdminDates.format(device.linkedAt)}",
            13f, AdminColors.secondary))
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Bản sao lưu vẫn còn", 14f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Gỡ liên kết thiết bị không xóa các phiên bản đã lưu.", 12f, AdminColors.secondary))
        ui.action(content, "Gỡ liên kết thiết bị", AdminColors.red) {
            host.confirm("unlink", id, "Gỡ thiết bị này?",
                "Bản sao lưu được giữ. Nhập mã yêu cầu demo để ghi nhận lý do.",
                danger = true, hint = "Mã yêu cầu, ví dụ YC-2026-014", confirm = "Gỡ liên kết")
        }
    }
}
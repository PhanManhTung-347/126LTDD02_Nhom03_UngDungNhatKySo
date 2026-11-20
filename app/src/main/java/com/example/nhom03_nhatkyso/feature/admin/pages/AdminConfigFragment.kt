package com.example.nhom03_nhatkyso.feature.admin.pages

import androidx.core.widget.doAfterTextChanged
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminConfigFragment : AdminPageFragment(R.layout.fragment_admin_config) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        content.removeAllViews()
        val quota = ui.field(content, "Dung lượng mỗi tài khoản (MB)",
            vm.draft("quota", s.config.quotaMb.toString()), number = true)
        val versions = ui.field(content, "Số phiên bản giữ lại (2–10)",
            vm.draft("versions", s.config.maxVersions.toString()), number = true)
        val warning = ui.field(content, "Ngưỡng cảnh báo (50–95%)",
            vm.draft("warning", s.config.warningPercent.toString()), number = true)
        quota.doAfterTextChanged { vm.draft("quota", it.toString(), true) }
        versions.doAfterTextChanged { vm.draft("versions", it.toString(), true) }
        warning.doAfterTextChanged { vm.draft("warning", it.toString(), true) }
        val card = ui.card(content)
        ui.add(card, ui.text("Quy tắc lưu trữ", 17f, AdminColors.navy, true), 0)
        ui.add(card, ui.text("1 thiết bị/tài khoản · luôn bảo vệ bản hợp lệ mới nhất · sao lưu tự động theo cài đặt USER.",
            13f, AdminColors.secondary))
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Áp dụng từ lần sao lưu tiếp theo", 13f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Không xóa ngay dữ liệu đang lưu. Backend sau này phải kiểm tra quota cho từng tài khoản.",
            12f, AdminColors.secondary))
        ui.action(content, "Lưu cấu hình") {
            val q = quota.text.toString().toIntOrNull()
            val v = versions.text.toString().toIntOrNull()
            val w = warning.text.toString().toIntOrNull()
            if (q == null || v == null || w == null) {
                vm.tell("Nhập đủ ba giá trị số hợp lệ."); return@action
            }
            try { AdminRules.validateConfig(AdminConfig(q, v, w)) }
            catch (e: IllegalArgumentException) { vm.tell(e.message.orEmpty()); return@action }
            host.confirm("config", "", "Lưu cấu hình mới?",
                "$q MB/tài khoản · $v phiên bản · cảnh báo $w%.",
                value = "$q|$v|$w", confirm = "Lưu cấu hình")
        }
    }
}
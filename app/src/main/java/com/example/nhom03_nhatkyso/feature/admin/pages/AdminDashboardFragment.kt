package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminDashboardFragment : AdminPageFragment(R.layout.fragment_admin_dashboard) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        content.removeAllViews()
        ui.badge(content, "NHẬT KÝ SỐ · QUẢN TRỊ DEMO")
        ui.heading(content, "Tổng quan vận hành", "Tổng quan vận hành · ${AdminDates.format(System.currentTimeMillis(), "dd/MM/yyyy")}")
        val failed = s.backups.count { it.status == BackupStatus.FAILED }
        val valid = s.backups.filter { it.status == BackupStatus.VALID }.map { it.userId }.distinct().size
        val hero = ui.hero(content, "Hệ thống sẵn sàng", "$valid / ${s.users.size} tài khoản được bảo vệ bằng bản sao lưu hợp lệ.")
        ui.action(hero, if (failed == 0) "Xem các bản sao lưu" else "Kiểm tra $failed bản sao lưu lỗi", android.graphics.Color.WHITE) {
            vm.draft("backupFilter", if (failed == 0) "Tất cả" else "Lỗi", true)
            vm.go("backups", true)
        }
        ui.pair(content, Triple(s.users.size.toString(), "Tài khoản", AdminColors.navy),
            Triple(s.devices.size.toString(), "Thiết bị liên kết", AdminColors.violet))
        ui.pair(content, Triple("${AdminRules.usedMb(s)} MB", "Dung lượng đã dùng", AdminColors.green),
            Triple(failed.toString(), "Bản sao lưu lỗi", AdminColors.red))
        val points = (6 downTo 0).map { days ->
            val start = AdminDates.startOfDay(AdminDates.daysAgo(days))
            AdminChartPoint(AdminDates.format(start, "dd/MM"),
                s.visits.filter { it.at in start until (start + 86_400_000L) }.map { it.userId }.distinct().size)
        }
        ui.activityChart(content, "Nhịp hoạt động", "Tài khoản truy cập trong 7 ngày gần nhất", points)
        ui.add(content, ui.text("Quản lý nhanh", 18f, AdminColors.navy, true), 24)
        ui.item(content, "Tài khoản & thiết bị", "Kiểm tra trạng thái và thiết bị liên kết") { vm.go("users", true) }
        ui.item(content, "Nhật ký quản trị", "Theo dõi những thay đổi quan trọng") { vm.go("audit") }
    }
}

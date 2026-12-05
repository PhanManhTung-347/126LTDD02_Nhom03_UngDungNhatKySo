package com.example.nhom03_nhatkyso.feature.admin.pages

import android.widget.LinearLayout
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.*
import java.util.Calendar

class AdminStatsFragment : AdminPageFragment(R.layout.fragment_admin_stats) {
    override fun render(snapshot: AdminSnapshot?) {
        val s = snapshot ?: return
        content.removeAllViews()
        val days = if (vm.draft("statsDays", "7") == "30") 30 else 7
        val filters = ui.row()
        ui.add(content, filters, 0)
        listOf(7, 30).forEach { period ->
            filters.addView(ui.chip("$period ngày", period == days) {
                vm.draft("statsDays", period.toString(), true)
                render(s)
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ui.dp(8) })
        }
        val now = System.currentTimeMillis()
        val today = AdminDates.startOfDay(now)
        val start = AdminDates.daysAgo(days - 1, today)
        val visits = s.visits.filter { it.at in start..now }
        val backups = s.backups.filter { it.createdAt in start..now }
        val success = backups.count { it.status == BackupStatus.VALID }
        ui.add(content, ui.text("${AdminDates.format(start, "dd/MM")} – ${AdminDates.format(now, "dd/MM/yyyy")}",
            12f, AdminColors.secondary), 14)
        ui.pair(content, Triple(s.users.size.toString(), "Tài khoản", AdminColors.navy),
            Triple("+${s.users.count { it.joinedAt in start..now }}", "Đăng ký mới", AdminColors.violet))
        val daily = (days - 1 downTo 0).map { offset ->
            val from = AdminDates.daysAgo(offset, today)
            val until = Calendar.getInstance().apply {
                timeInMillis = from; add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
            from to visits.asSequence().filter { it.at >= from && it.at < until }
                .map { it.userId }.distinct().count()
        }
        val points = if (days == 7) daily.map { (date, count) ->
            AdminChartPoint(AdminDates.format(date, "EE"), count)
        } else daily.chunked(5).mapIndexed { index, group ->
            AdminChartPoint("Nhóm ${index + 1}", (group.sumOf { it.second } + group.size / 2) / group.size)
        }
        ui.activityChart(content, "Người dùng hoạt động",
            if (days == 7) "Số người dùng theo ngày" else "Trung bình/ngày của mỗi nhóm 5 ngày", points)
        val card = ui.card(content)
        ui.add(card, ui.text("Sao lưu trong kỳ", 17f, AdminColors.navy, true), 0)
        statRow(card, "Tỷ lệ hợp lệ", if (backups.isEmpty()) "—" else "${success * 100 / backups.size}%")
        statRow(card, "Bản lỗi / tổng bản", "${backups.size - success} / ${backups.size}")
        statRow(card, "Dung lượng đang lưu", "${AdminRules.usedMb(s)} MB")
        ui.action(content, "Xem các lượt thất bại", AdminColors.soft) {
            vm.draft("backupFilter", "Lỗi", true); vm.go("backups", true)
        }.setTextColor(AdminColors.navy)
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Phạm vi thống kê", 14f, AdminColors.navy, true), 0)
        ui.add(note, ui.text("Dữ liệu tổng hợp; không thống kê cảm xúc, vị trí hoặc nội dung nhật ký của từng người.",
            12f, AdminColors.secondary))
    }

    private fun statRow(parent: LinearLayout, label: String, value: String) {
        val row = ui.row()
        row.addView(ui.text(label, 13f, AdminColors.secondary), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(ui.text(value, 13f, AdminColors.navy, true))
        ui.add(parent, row, 12)
    }
}
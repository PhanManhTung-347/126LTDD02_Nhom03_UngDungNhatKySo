package com.example.nhom03_nhatkyso.feature.admin.pages

import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.AdminChartPoint
import com.example.nhom03_nhatkyso.feature.admin.AdminColors
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import java.text.NumberFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AdminStatsFragment : AdminPageFragment(R.layout.fragment_admin_stats) {

    override val needsData = false

    private data class DailyStats(
        val day: String,
        val accountsLastSeen: Int,
        val backupsReady: Long,
        val backupsFailed: Long
    )

    override fun render(snapshot: AdminSnapshot?) {
        val days = if (vm.draft("statsDays", "7") == "30") 30 else 7
        load(days)
    }

    private fun load(days: Int) {
        content.removeAllViews()

        val container = (requireActivity().application as NhatKySoApplication).container
        val adminId = container.session?.id
        if (adminId == null) {
            ui.add(content, ui.text("Hãy đăng nhập lại bằng tài khoản quản trị."), 0)
            return
        }

        val filters = ui.row()
        val chips = listOf(7, 30).map { period ->
            ui.chip("$period ngày", selected = period == days) {
                vm.draft("statsDays", period.toString(), true)
                load(period)
            }.also { chip ->
                filters.addView(
                    chip,
                    LinearLayout.LayoutParams(-2, -2).apply {
                        marginEnd = ui.dp(8)
                    }
                )
                chip.isEnabled = false
            }
        }
        ui.add(content, filters, 0)

        val results = ui.column()
        ui.add(content, results)
        ui.add(results, ui.text("Đang tải thống kê…"), 0)

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val rows = vm.statistics(adminId, days)
                val stats = List(rows.length()) { index ->
                    val row = rows.getJSONObject(index)
                    DailyStats(
                        day = row.getString("day"),
                        accountsLastSeen = row.getInt("usersLastSeen"),
                        backupsReady = row.getLong("backupsReady"),
                        backupsFailed = row.getLong("backupsFailed")
                    )
                }

                results.removeAllViews()
                if (stats.isEmpty()) {
                    ui.add(results, ui.text("Server chưa trả dữ liệu thống kê."), 0)
                } else {
                    showStats(results, stats, days)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                results.removeAllViews()
                ui.add(
                    results,
                    ui.text(error.message ?: "Không tải được thống kê."),
                    0
                )
            }

            ui.action(results, "Tải lại") { load(days) }
            chips.forEach { it.isEnabled = true }
        }
    }

    private fun showStats(
        parent: LinearLayout,
        stats: List<DailyStats>,
        days: Int
    ) {
        val first = dayLabel(stats.first().day, includeYear = true)
        val last = dayLabel(stats.last().day, includeYear = true)
        ui.add(parent, ui.text("$first – $last · UTC", 13f, AdminColors.secondary), 0)

        val ready = stats.sumOf { it.backupsReady }
        val failed = stats.sumOf { it.backupsFailed }
        val total = ready + failed

        ui.pair(
            parent,
            Triple(ready.toString(), "Bản sao lưu thành công", AdminColors.green),
            Triple(failed.toString(), "Bản sao lưu lỗi", AdminColors.red)
        )

        val percentage = if (total == 0L) {
            "Chưa có bản sao lưu trong kỳ"
        } else {
            NumberFormat.getPercentInstance().apply {
                maximumFractionDigits = 1
            }.format(ready.toDouble() / total.toDouble())
        }
        ui.metric(parent, percentage, "Tỷ lệ sao lưu thành công", AdminColors.navy)

        val points = if (days == 7) {
            stats.map { day ->
                AdminChartPoint(dayLabel(day.day), day.accountsLastSeen)
            }
        } else {
            stats.chunked(5).map { group ->
                AdminChartPoint(
                    dayLabel(group.first().day),
                    group.maxOf { it.accountsLastSeen }
                )
            }
        }

        val caption = if (days == 7) {
            "Số tài khoản theo ngày ghi nhận lần hoạt động gần nhất"
        } else {
            "Mức cao nhất trong mỗi nhóm 5 ngày. Nhãn là ngày đầu nhóm."
        }
        ui.activityChart(parent, "Lần hoạt động gần nhất", caption, points)

        ui.action(parent, "Mở danh sách bản sao lưu lỗi") {
            vm.draft("remoteBackupStatus", "FAILED", true)
            vm.go("backups", true)
        }
    }

    private fun dayLabel(isoDay: String, includeYear: Boolean = false): String {
        val parts = isoDay.split('-')
        if (parts.size != 3) return isoDay

        val date = "${parts[2]}/${parts[1]}"
        return if (includeYear) "$date/${parts[0]}" else date
    }
}
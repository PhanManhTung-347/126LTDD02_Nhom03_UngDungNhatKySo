package com.example.nhom03_nhatkyso.feature.admin.pages

import android.os.Build
import android.text.format.Formatter
import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.AdminDates
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import java.time.OffsetDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AdminBackupsFragment :
    AdminBackupListPage(R.layout.fragment_admin_backups)

abstract class AdminBackupListPage(
    layoutId: Int,
    private val accountHistory: Boolean = false
) : AdminPageFragment(layoutId) {

    override val needsData = false

    private val pageSize = 20
    private var offset = 0

    override fun render(snapshot: AdminSnapshot?) {
        load()
    }

    private fun load() {
        content.removeAllViews()

        val application = requireActivity().application as NhatKySoApplication
        val container = application.container
        val adminId = container.session?.id
        if (adminId == null) {
            ui.add(content, ui.text("Hãy đăng nhập lại bằng tài khoản quản trị."), 0)
            return
        }

        val accountId = if (accountHistory) {
            tag.orEmpty().substringAfter('/', "").ifBlank {
                showMissing()
                return
            }
        } else {
            null
        }

        val filterKey = if (accountHistory) {
            "historyBackupStatus"
        } else {
            "remoteBackupStatus"
        }

        val status = vm.draft(filterKey, "")
        val filters = ui.row()
        val chips = listOf(
            "" to "Tất cả",
            "READY" to "Hợp lệ",
            "FAILED" to "Bản lỗi"
        ).map { (value, label) ->
            ui.chip(label, selected = status == value) {
                vm.draft(filterKey, value, true)
                offset = 0
                load()
            }.also { chip ->
                val params = LinearLayout.LayoutParams(0, -2, 1f).apply {
                    if (filters.childCount > 0) marginStart = ui.dp(6)
                }
                filters.addView(chip, params)
                chip.isEnabled = false
            }
        }

        ui.add(content, filters, 0)
        val results = ui.column()
        ui.add(content, results)
        ui.add(results, ui.text("Đang tải danh sách sao lưu…"), 0)


        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val rows = vm.backups(adminId, offset, pageSize, accountId, status)
                results.removeAllViews()

                if (rows.length() == 0) {
                    val emptyMessage = when {
                        offset > 0 -> "Đã đến cuối danh sách."
                        accountHistory -> "Tài khoản này chưa có bản sao lưu ở bộ lọc đã chọn."
                        else -> "Chưa có bản sao lưu ở bộ lọc này."
                    }
                    ui.add(results, ui.text(emptyMessage), 0)
                }

                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    val id = row.getString("id")
                    val email = row.getString("email")
                    val label = backupStatusLabel(row.getString("status"))
                    val time = backupTimeLabel(row.getString("createdAt"))
                    val size = Formatter.formatFileSize(
                        requireContext(), row.getLong("byteCount")
                    )

                    ui.item(results, email, "$label · $time · $size") {
                        vm.go("backup/$id")
                    }
                }

                if (offset > 0) {
                    ui.action(results, "Trang trước") {
                        offset -= pageSize
                        load()
                    }
                }

                if (rows.length() == pageSize) {
                    ui.action(results, "Trang sau") {
                        offset += pageSize
                        load()
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                results.removeAllViews()
                ui.add(
                    results,
                    ui.text(error.message ?: "Không tải được danh sách sao lưu."),
                    0
                )
            }

            ui.action(results, "Tải lại") { load() }
            chips.forEach { it.isEnabled = true }
        }
    }
}

internal fun backupStatusLabel(status: String): String = when (status) {
    "READY" -> "Hợp lệ"
    "FAILED" -> "Thất bại"
    else -> status
}

internal fun backupTimeLabel(raw: String): String {
    if (raw.isBlank()) return "Chưa có"
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return raw

    return runCatching {
        AdminDates.format(OffsetDateTime.parse(raw).toInstant().toEpochMilli())
    }.getOrDefault(raw)
}
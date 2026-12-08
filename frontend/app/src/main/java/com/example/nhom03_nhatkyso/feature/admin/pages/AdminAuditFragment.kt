package com.example.nhom03_nhatkyso.feature.admin.pages

import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AdminAuditFragment : AdminPageFragment(R.layout.fragment_admin_audit) {

    override val needsData = false

    private val pageSize = 20
    private val cursors = mutableListOf<Long?>(null)

    override fun render(snapshot: AdminSnapshot?) {
        showPage()
    }

    private fun showPage() {
        content.removeAllViews()

        val container = (requireActivity().application as NhatKySoApplication).container
        val adminId = container.session?.id
        if (adminId == null) {
            ui.add(content, ui.text("Hãy đăng nhập lại bằng tài khoản quản trị."), 0)
            return
        }

        val keyword = vm.draft("remoteAuditQuery", "")
        val input = ui.field(content, "Tìm mã thao tác hoặc đối tượng", keyword)

        val searchButton = ui.action(content, "Tìm kiếm") {
            val value = input.text.toString().trim()
            if (value.length > 150) {
                input.error = "Từ khóa tối đa 150 ký tự."
                return@action
            }

            vm.draft("remoteAuditQuery", value, true)
            cursors.clear()
            cursors.add(null)
            showPage()
        }
        searchButton.isEnabled = false

        val results = ui.column()
        ui.add(content, results)
        ui.add(results, ui.text("Đang tải nhật ký quản trị…"), 0)

        val before = cursors.last()

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val rows = vm.audit(adminId, pageSize, before, keyword)
                results.removeAllViews()

                if (rows.length() == 0) {
                    val message = if (before == null) {
                        "Chưa có sự kiện phù hợp."
                    } else {
                        "Đã đến cuối danh sách."
                    }
                    ui.add(results, ui.text(message), 0)
                }

                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    val id = row.getLong("id")
                    val title = auditActionLabel(row.getString("action"))
                    val target = row.getString("target")
                    val time = backupTimeLabel(row.getString("createdAt"))

                    ui.item(results, title, "$time · $target") {
                        vm.go("auditDetail/$id")
                    }
                }

                if (rows.length() == pageSize) {
                    val lastId = rows.getJSONObject(rows.length() - 1).getLong("id")
                    ui.action(results, "Trang sau") {
                        cursors.add(lastId)
                        showPage()
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                results.removeAllViews()
                ui.add(
                    results,
                    ui.text(error.message ?: "Không tải được nhật ký quản trị."),
                    0
                )
            }

            if (cursors.size > 1) {
                ui.action(results, "Trang trước") {
                    cursors.removeAt(cursors.lastIndex)
                    showPage()
                }
            }

            ui.action(results, "Tải lại") { showPage() }
            searchButton.isEnabled = true
        }
    }
}

internal fun auditActionLabel(action: String): String = when (action) {
    "ACCOUNT_LOCK" -> "Khóa tài khoản"
    "ACCOUNT_UNLOCK" -> "Mở khóa tài khoản"
    "DEVICE_REVOKE" -> "Thu hồi phiên đăng nhập"
    "BACKUP_RETRY" -> "Thử lại sao lưu"
    "BACKUP_DELETE" -> "Xóa phiên bản sao lưu"
    "BACKUP_RESTORE" -> "Khôi phục bản sao lưu"
    "BACKUP_POLICY_UPDATE" -> "Đổi cấu hình sao lưu"
    "PASSWORD_CHANGE" -> "Đổi mật khẩu"
    else -> action
}
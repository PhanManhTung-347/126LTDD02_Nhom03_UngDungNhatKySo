package com.example.nhom03_nhatkyso.feature.admin.pages

import android.text.format.Formatter
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.AppContainer
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.data.remote.ApiFailure
import com.example.nhom03_nhatkyso.feature.admin.AdminColors
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

class AdminBackupDetailFragment :
    AdminPageFragment(R.layout.fragment_admin_backup_detail) {

    override val needsData = false

    private val container: AppContainer
        get() = (requireActivity().application as NhatKySoApplication).container

    override fun render(snapshot: AdminSnapshot?) {
        val id = tag.orEmpty().substringAfter('/', "")
        if (id.isBlank()) {
            showMissing()
            return
        }
        load(id)
    }

    private fun load(id: String) {
        showMessage("Đang tải thông tin sao lưu…")
        val adminId = container.session?.id
        if (adminId == null) {
            showMessage("Hãy đăng nhập lại bằng tài khoản quản trị.")
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                showBackup(adminId, vm.backup(adminId, id))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (error is ApiFailure && error.status == 404) {
                    showMissing()
                } else {
                    showMessage(error.message ?: "Không tải được chi tiết sao lưu.")
                    ui.action(content, "Tải lại") { load(id) }
                }
            }
        }
    }

    private fun showBackup(adminId: String, row: JSONObject) {
        val id = row.getString("id")
        val status = row.getString("status")
        val time = backupTimeLabel(row.getString("createdAt"))
        val size = Formatter.formatFileSize(requireContext(), row.getLong("byteCount"))

        val statusColor = when (status) {
            "READY" -> AdminColors.green
            "FAILED" -> AdminColors.red
            else -> AdminColors.secondary
        }

        content.removeAllViews()
        val card = ui.card(content)
        ui.heading(card, row.getString("email"))
        ui.badge(card, backupStatusLabel(status), statusColor)
        ui.add(
            card,
            ui.text(
                "Thời điểm: $time\nDung lượng: $size\nMã phiên bản: $id",
                13f,
                AdminColors.secondary
            )
        )

        when (status) {
            "FAILED" -> {
                val reason = if (row.isNull("error")) "" else row.optString("error")
                val message = reason.ifBlank { "Server chưa cung cấp chi tiết." }
                ui.add(card, ui.text("Nguyên nhân: $message", 13f, AdminColors.red))

                ui.action(content, "Thử lại sao lưu") {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Thử lại sao lưu?")
                        .setMessage("Server sẽ tạo phiên bản mới từ dữ liệu đã đồng bộ của tài khoản.")
                        .setNegativeButton("Hủy", null)
                        .setPositiveButton("Thử lại") { _, _ -> retry(adminId, id) }
                        .show()
                }
            }

            "READY" -> {
                if (!row.has("isLatestReady") || row.isNull("isLatestReady")) {
                    ui.add(card, ui.text("Chưa tải được trạng thái bảo vệ của phiên bản."))
                } else if (row.getBoolean("isLatestReady")) {
                    ui.badge(card, "Bản hợp lệ mới nhất · được bảo vệ")
                } else {
                    ui.action(content, "Xóa phiên bản cũ", AdminColors.red) {
                        MaterialAlertDialogBuilder(requireContext())
                            .setTitle("Xóa phiên bản sao lưu?")
                            .setMessage("Phiên bản này sẽ bị xóa khỏi lịch sử sao lưu.")
                            .setNegativeButton("Hủy", null)
                            .setPositiveButton("Xóa") { _, _ -> deleteBackup(adminId, id) }
                            .show()
                    }
                }
            }
        }
    }

    private fun retry(adminId: String, id: String) {
        showMessage("Đang yêu cầu server tạo bản sao lưu…")

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val newId = vm.retryBackup(adminId, id)

                content.removeAllViews()
                ui.heading(content, "Đã tạo bản sao lưu mới")
                ui.action(content, "Xem phiên bản mới") { vm.go("backup/$newId") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showMessage(error.message ?: "Chưa nhận được kết quả thử lại sao lưu.")

                val failedId = (error as? ApiFailure)
                    ?.takeIf { it.status == 409 }
                    ?.problem()
                    ?.optString("backupId")
                    .orEmpty()

                if (failedId.isNotBlank()) {
                    ui.action(content, "Xem phiên bản vừa thất bại") {
                        vm.go("backup/$failedId")
                    }
                }

                ui.action(content, "Quay lại danh sách") { returnToPreviousPage() }
            }
        }
    }

    private fun deleteBackup(adminId: String, id: String) {
        showMessage("Đang xóa phiên bản sao lưu…")

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                vm.deleteBackup(adminId, id)
                vm.tell("Đã xóa phiên bản sao lưu.")
                returnToPreviousPage()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                vm.tell(error.message ?: "Chưa nhận được kết quả xóa sao lưu.")
                load(id)
            }
        }
    }

    private fun returnToPreviousPage() {
        if (!vm.back()) vm.go("backups", true)
    }

    private fun showMessage(message: String) {
        content.removeAllViews()
        ui.add(content, ui.text(message), 0)
    }
}
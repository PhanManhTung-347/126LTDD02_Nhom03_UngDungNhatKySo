package com.example.nhom03_nhatkyso.feature.admin.pages

import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.data.remote.ApiFailure
import com.example.nhom03_nhatkyso.feature.admin.AdminColors
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

class AdminAuditDetailFragment :
    AdminPageFragment(R.layout.fragment_admin_audit_detail) {

    override val needsData = false

    override fun render(snapshot: AdminSnapshot?) {
        val id = tag.orEmpty().substringAfter('/', "").toLongOrNull()
        if (id == null || id <= 0) {
            showMissing()
            return
        }

        load(id)
    }

    private fun load(id: Long) {
        val container = (requireActivity().application as NhatKySoApplication).container
        val adminId = container.session?.id
        if (adminId == null) {
            showMessage("Hãy đăng nhập lại bằng tài khoản quản trị.")
            return
        }

        showMessage("Đang tải chi tiết sự kiện…")

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                showEvent(vm.auditEvent(adminId, id.toString()))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (error is ApiFailure && error.status == 404) {
                    showMissing()
                } else {
                    showMessage(error.message ?: "Không tải được chi tiết sự kiện.")
                    ui.action(content, "Tải lại") { load(id) }
                }
            }
        }
    }

    private fun showEvent(event: JSONObject) {
        val id = event.getLong("id")
        val action = event.getString("action")
        val actorId = event.getString("actorId")
        val target = event.getString("target")
        val time = backupTimeLabel(event.getString("createdAt"))

        content.removeAllViews()
        val card = ui.card(content)
        ui.heading(card, auditActionLabel(action), "Sự kiện #$id")

        ui.add(card, ui.text("Thời điểm: $time", 13f, AdminColors.secondary))
        ui.add(card, ui.text("Mã thao tác: $action", 13f, AdminColors.secondary))
        ui.add(card, ui.text("Mã tài khoản thực hiện: $actorId", 13f))
        ui.add(card, ui.text("Đối tượng: $target", 13f))
    }

    private fun showMessage(message: String) {
        content.removeAllViews()
        ui.add(content, ui.text(message), 0)
    }
}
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
import org.json.JSONArray
import org.json.JSONObject

class AdminUserDetailFragment :
    AdminPageFragment(R.layout.fragment_admin_user_detail) {

    override val needsData = false

    private val container: AppContainer
        get() = (requireActivity().application as NhatKySoApplication).container

    override fun render(snapshot: AdminSnapshot?) {
        val accountId = tag.orEmpty().substringAfter('/', "")
        if (accountId.isBlank()) {
            showMissing()
            return
        }
        load(accountId)
    }

    private fun load(accountId: String) {
        showMessage("Đang tải thông tin tài khoản…")
        val adminId = container.session?.id
        if (adminId == null) {
            showMessage("Hãy đăng nhập lại bằng tài khoản quản trị.")
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                showAccount(adminId, accountId, vm.account(adminId, accountId))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (error is ApiFailure && error.status == 404) {
                    showMissing()
                } else {
                    showMessage(error.message ?: "Không tải được thông tin tài khoản.")
                    ui.action(content, "Tải lại") { load(accountId) }
                }
            }
        }
    }

    private fun showAccount(adminId: String, accountId: String, account: JSONObject) {
        val email = account.getString("email")
        val name = account.optString("displayName").ifBlank { email }
        val locked = account.optBoolean("locked")
        val verified = account.optBoolean("verified")
        val registeredAt = backupTimeLabel(account.optString("createdAt"))
        val mediaSize = Formatter.formatFileSize(
            requireContext(), account.optLong("mediaBytes")
        )

        content.removeAllViews()
        val profile = ui.card(content)
        ui.heading(profile, name, email)
        ui.badge(
            profile,
            if (locked) "Đã khóa" else "Đang hoạt động",
            if (locked) AdminColors.red else AdminColors.green
        )
        ui.badge(
            profile,
            if (verified) "Email đã xác minh" else "Email chưa xác minh",
            if (verified) AdminColors.green else AdminColors.secondary
        )
        ui.add(
            profile,
            ui.text(
                "Đăng ký: $registeredAt\nDung lượng ảnh: $mediaSize",
                13f,
                AdminColors.secondary
            )
        )

        ui.item(content, "Xem lịch sử sao lưu", "Các phiên bản đã lưu của tài khoản") {
            vm.go("history/$accountId")
        }

        val sessions = ui.column()
        ui.add(content, sessions, 20)
        ui.heading(sessions, "Phiên đăng nhập")

        val devices = account.optJSONArray("devices") ?: JSONArray()
        if (devices.length() == 0) {
            ui.add(sessions, ui.text("Tài khoản này chưa có phiên đăng nhập."))
        }

        for (index in 0 until devices.length()) {
            showDevice(sessions, adminId, accountId, devices.getJSONObject(index))
        }
    }

    private fun showDevice(
        parent: android.widget.LinearLayout,
        adminId: String,
        accountId: String,
        device: JSONObject
    ) {
        val sessionId = device.getString("id")
        val name = device.optString("deviceName").ifBlank { "Thiết bị chưa đặt tên" }
        val createdAt = backupTimeLabel(device.optString("createdAt"))
        val lastSeen = backupTimeLabel(device.optString("seenAt"))
        val expiresAt = backupTimeLabel(device.optString("expiresAt"))
        val revoked = !device.isNull("revokedAt")

        val card = ui.card(parent)
        ui.heading(card, name)
        ui.add(
            card,
            ui.text(
                "Đăng nhập: $createdAt\nHoạt động gần nhất: $lastSeen\nHết hạn: $expiresAt",
                13f,
                AdminColors.secondary
            )
        )

        if (revoked) {
            val revokedAt = backupTimeLabel(device.getString("revokedAt"))
            ui.badge(card, "Đã thu hồi · $revokedAt", AdminColors.red)
        } else {
            ui.action(card, "Thu hồi phiên", AdminColors.red) {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Thu hồi phiên đăng nhập?")
                    .setMessage("Người dùng sẽ phải đăng nhập lại trên thiết bị $name.")
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Thu hồi") { _, _ ->
                        revokeSession(adminId, accountId, sessionId)
                    }
                    .show()
            }
        }
    }

    private fun revokeSession(adminId: String, accountId: String, sessionId: String) {
        showMessage("Đang thu hồi phiên đăng nhập…")

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                vm.revokeDevice(adminId, accountId, sessionId)
                vm.tell("Đã thu hồi phiên đăng nhập.")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                vm.tell(error.message ?: "Chưa nhận được kết quả thu hồi phiên.")
            }

            load(accountId)
        }
    }

    private fun showMessage(message: String) {
        content.removeAllViews()
        ui.add(content, ui.text(message), 0)
    }
}
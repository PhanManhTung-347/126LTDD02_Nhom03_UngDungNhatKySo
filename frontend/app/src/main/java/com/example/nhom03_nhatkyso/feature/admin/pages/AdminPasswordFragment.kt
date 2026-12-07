package com.example.nhom03_nhatkyso.feature.admin.pages

import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.auth.SessionNavigator
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.core.validation.ValidationUi
import com.example.nhom03_nhatkyso.data.remote.ApiFailure
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.feature.admin.AdminColors
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AdminPasswordFragment : AdminPageFragment(R.layout.fragment_admin_password) {

    override val needsData = false

    override fun render(snapshot: AdminSnapshot?) {
        content.removeAllViews()

        val activity = requireActivity()
        val container = (activity.application as NhatKySoApplication).container
        val session = container.session

        if (session == null || session.role != UserRole.ADMIN) {
            ui.add(content, ui.text("Hãy đăng nhập lại bằng tài khoản quản trị."), 0)
            return
        }

        val card = ui.card(content)
        val current = ui.field(card, "Mật khẩu hiện tại", password = true)
        val next = ui.field(card, "Mật khẩu mới", password = true)
        val repeat = ui.field(card, "Nhập lại mật khẩu mới", password = true)
        val fields = listOf(current, next, repeat)

        ValidationUi.watchEdit(current, NksValidation::loginPassword)
        ValidationUi.watchEdit(next) { NksValidation.newPassword(it) }
        ValidationUi.watchEdit(repeat) {
            NksValidation.confirmation(next.text.toString(), it)
        }

        var submitting = false

        ui.action(card, "Lưu mật khẩu mới") {
            if (submitting) return@action

            val currentPassword = current.text.toString()
            val newPassword = next.text.toString()
            val repeatedPassword = repeat.text.toString()

            val newPasswordError = NksValidation.newPassword(newPassword)
                ?: if (newPassword == currentPassword) {
                    "Mật khẩu mới phải khác mật khẩu hiện tại."
                } else {
                    null
                }

            val valid = ValidationUi.showEdits(
                current to NksValidation.loginPassword(currentPassword),
                next to newPasswordError,
                repeat to NksValidation.confirmation(newPassword, repeatedPassword)
            )
            if (!valid) return@action

            vm.clearMessage()
            submitting = true
            fields.forEach { it.isEnabled = false }

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    vm.changePassword(session.id, currentPassword, newPassword)

                    fields.forEach { it.text?.clear() }
                    Toast.makeText(
                        activity,
                        "Đã đổi mật khẩu. Hãy đăng nhập lại.",
                        Toast.LENGTH_LONG
                    ).show()
                    SessionNavigator.logout(activity)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    fields.forEach { it.isEnabled = true }
                    submitting = false

                    val apiError = error as? ApiFailure
                    val title = apiError?.problem()?.optString("title")

                    when {
                        apiError?.status == 400 && title == "invalid_password" -> {
                            current.requestFocus()
                            current.error = "Mật khẩu hiện tại chưa đúng."
                        }
                        apiError?.status == 401 -> {
                            vm.tell("Phiên đăng nhập đã hết hiệu lực. Hãy đăng nhập lại.")
                        }
                        apiError?.status == 429 -> {
                            vm.tell("Đã gửi quá nhiều yêu cầu. Hãy thử lại sau.")
                        }
                        else -> {
                            vm.tell(error.message ?: "Chưa xác nhận được kết quả đổi mật khẩu.")
                        }
                    }
                }
            }
        }

        val note = ui.card(content, AdminColors.soft)
        ui.heading(note, "Đăng nhập lại sau khi đổi mật khẩu")
        ui.add(
            note,
            ui.text(
                "Dùng mật khẩu mới từ 12 đến 128 ký tự. " +
                        "Sau khi lưu thành công, các phiên đăng nhập của tài khoản sẽ hết hiệu lực.",
                13f,
                AdminColors.secondary
            )
        )
    }
}
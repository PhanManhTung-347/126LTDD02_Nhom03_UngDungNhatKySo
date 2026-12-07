package com.example.nhom03_nhatkyso.feature.admin.pages

import android.text.InputFilter
import android.widget.EditText
import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.feature.admin.AdminColors
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AdminUsersFragment :
    AdminPageFragment(R.layout.fragment_admin_users) {

    override val needsData = false

    private var busy = false
    private var appliedQuery = ""
    private var lockedFilter: Boolean? = null
    private var offset = 0
    private val pageSize = 30

    override fun render(snapshot: AdminSnapshot?) {
        busy = false
        content.removeAllViews()

        val application =
            requireActivity().application as NhatKySoApplication
        val container = application.container
        val session = container.session

        if (session?.role != UserRole.ADMIN) {
            ui.heading(content, "Cần đăng nhập Admin", "Hãy xác thực OTP trước.")
            return
        }

        val queryField = ui.field(content, "Nhập tên hoặc email", appliedQuery)
        queryField.filters = arrayOf(InputFilter.LengthFilter(120))

        var filters = ui.row()
        ui.add(content, filters)

        val status = ui.text("")
        ui.add(content, status)

        val list = ui.column()
        ui.add(content, list, 0)

        fun redrawFilters(onSelect: (Boolean?) -> Unit) {
            filters.removeAllViews()
            listOf(
                "Tất cả" to null,
                "Đang mở" to false,
                "Đã khóa" to true
            ).forEach { (label, value) ->
                val chip = ui.chip(label, lockedFilter == value) {
                    if (!busy) onSelect(value)
                }
                filters.addView(
                    chip,
                    LinearLayout.LayoutParams(-2, -2).apply {
                        marginEnd = ui.dp(6)
                    }
                )
            }
        }

        fun launchRequest(work: suspend () -> Unit) {
            if (busy) return
            busy = true

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    work()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    status.text = error.message ?: "Chưa thực hiện được thao tác."
                } finally {
                    busy = false
                }
            }
        }

        fun showLockDialog(name: String, email: String, locked: Boolean,
                           onConfirm: (String) -> Unit) {
            val action = if (locked) "Mở khóa" else "Khóa"
            val reasonInput = EditText(requireContext()).apply {
                hint = "Nhập lý do"
                setSingleLine(true)
                filters == arrayOf(InputFilter.LengthFilter(100))
            }

            val dialog = MaterialAlertDialogBuilder(requireContext())
                .setTitle("$action tài khoản")
                .setMessage("$name · $email")
                .setView(reasonInput)
                .setNegativeButton("Hủy", null)
                .setPositiveButton(action, null)
                .create()

            dialog.setOnShowListener {
                dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                    .setOnClickListener {
                        val reason = reasonInput.text.toString().trim()
                        if (reason.length < 5) {
                            reasonInput.error = "Nhập ít nhất 5 ký tự."
                            return@setOnClickListener
                        }

                        dialog.dismiss()
                        onConfirm(reason)
                    }
            }

            dialog.show()
        }

        suspend fun loadAccounts() {
            status.text = "Đang tải danh sách…"
            list.removeAllViews()

            val accounts = vm.accounts(session.id, appliedQuery, offset, pageSize + 1, lockedFilter)
            val visibleCount = minOf(accounts.length(), pageSize)

            status.text = if (visibleCount == 0) {
                "Không có tài khoản phù hợp."
            } else {
                "Hiển thị ${offset + 1}–${offset + visibleCount}"
            }

            for (index in 0 until visibleCount) {
                val account = accounts.getJSONObject(index)
                val id = account.getString("id")
                val name = account.getString("displayName")
                val email = account.getString("email")
                val locked = account.getBoolean("locked")

                val card = ui.card(list)
                ui.add(card, ui.text(name, 16f, AdminColors.navy, true), 0)
                ui.add(card, ui.text(email, 13f, AdminColors.secondary), 4)
                ui.badge(
                    card,
                    if (locked) "Đã khóa" else "Đang mở",
                    if (locked) AdminColors.amber else AdminColors.green
                )
                ui.action(card, "Xem chi tiết") {
                    if (!busy) {
                        vm.go("user/$id")
                    }
                }
                ui.action(card, if (locked) "Mở khóa" else "Khóa tài khoản") {
                    if (!busy) {
                        showLockDialog(name, email, locked) { reason ->
                            launchRequest {
                                vm.setLocked(session.id, id, !locked, reason)

                                // Tài khoản có thể biến mất khỏi bộ lọc sau khi đổi trạng thái.
                                loadAccounts()
                            }
                        }
                    }
                }
            }

            if (offset > 0) {
                ui.action(list, "Trang trước") {
                    launchRequest {
                        offset = maxOf(0, offset - pageSize)
                        loadAccounts()
                    }
                }
            }

            if (accounts.length() > pageSize) {
                ui.action(list, "Trang sau") {
                    launchRequest {
                        offset += pageSize
                        loadAccounts()
                    }
                }
            }
        }

        fun applyFilter(value: Boolean?) {
            launchRequest {
                lockedFilter = value
                offset = 0
                redrawFilters(::applyFilter)
                loadAccounts()
            }
        }

        redrawFilters(::applyFilter)

        ui.action(content, "Tìm / Tải lại") {
            launchRequest {
                appliedQuery = queryField.text.toString().trim()
                offset = 0
                loadAccounts()
            }
        }

        launchRequest { loadAccounts() }
    }
}
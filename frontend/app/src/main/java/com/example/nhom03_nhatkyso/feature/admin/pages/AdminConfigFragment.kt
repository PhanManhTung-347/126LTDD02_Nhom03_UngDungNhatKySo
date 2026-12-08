package com.example.nhom03_nhatkyso.feature.admin.pages

import android.widget.EditText
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.AppContainer
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

class AdminConfigFragment : AdminPageFragment(R.layout.fragment_admin_config) {

    override val needsData = false

    private val digits = Regex("[0-9]+")

    private val container: AppContainer
        get() = (requireActivity().application as NhatKySoApplication).container

    override fun render(snapshot: AdminSnapshot?) {
        loadPolicy()
    }

    private fun loadPolicy() {
        val adminId = container.session?.id
        if (adminId == null) {
            showMessage("Hãy đăng nhập lại bằng tài khoản quản trị.")
            return
        }

        showMessage("Đang tải cấu hình sao lưu…")

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                showForm(adminId, vm.policy(adminId))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showMessage(error.message ?: "Không tải được cấu hình sao lưu.")
                ui.action(content, "Tải lại") { loadPolicy() }
            }
        }
    }

    private fun showForm(adminId: String, policy: JSONObject) {
        val quotaMb = policy.getInt("quotaMb")
        val maxVersions = policy.getInt("maxVersions")
        val retentionDays = policy.getInt("retentionDays")
        val warningPercent = policy.getInt("warningPercent")

        content.removeAllViews()

        val quotaField = ui.field(
            content, "Dung lượng mỗi tài khoản (MiB)",
            quotaMb.toString(), number = true
        )
        val versionsField = ui.field(
            content, "Số phiên bản giữ lại",
            maxVersions.toString(), number = true
        )
        val retentionField = ui.field(
            content, "Thời gian giữ bản cũ (ngày)",
            retentionDays.toString(), number = true
        )
        val warningField = ui.field(
            content, "Ngưỡng cảnh báo (%)",
            warningPercent.toString(), number = true
        )

        listOf(quotaField, versionsField, retentionField, warningField)
            .forEach { field ->
                field.doAfterTextChanged { field.error = null }
            }

        ui.action(content, "Lưu cấu hình") {
            val quota = readNumber(quotaField, 10..500)
            val versions = readNumber(versionsField, 2..10)
            val retention = readNumber(retentionField, 7..365)
            val warning = readNumber(warningField, 50..95)

            if (quota == null || versions == null ||
                retention == null || warning == null
            ) {
                return@action
            }

            val payload = JSONObject().apply {
                put("quotaMb", quota)
                put("maxVersions", versions)
                put("retentionDays", retention)
                put("warningPercent", warning)
            }

            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Lưu cấu hình sao lưu?")
                .setMessage(
                    "$quota MiB mỗi tài khoản · $versions phiên bản\n" +
                            "Giữ bản cũ $retention ngày · Cảnh báo ở mức $warning%"
                )
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu") { _, _ ->
                    savePolicy(adminId, payload)
                }
                .show()
        }
    }

    private fun readNumber(field: EditText, range: IntRange): Int? {
        val input = field.text.toString().trim()

        if (!digits.matches(input)) {
            field.error = "Nhập số nguyên từ ${range.first} đến ${range.last}."
            return null
        }

        val number = input.toIntOrNull()
        if (number == null || number !in range) {
            field.error = "Giá trị phải từ ${range.first} đến ${range.last}."
            return null
        }

        return number
    }

    private fun savePolicy(adminId: String, payload: JSONObject) {
        showMessage("Đang lưu cấu hình sao lưu…")

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                showForm(adminId, vm.updatePolicy(adminId, payload))
                vm.tell("Đã lưu cấu hình sao lưu.")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showForm(adminId, payload)
                vm.tell(error.message ?: "Chưa xác nhận được kết quả lưu cấu hình.")
            }
        }
    }

    private fun showMessage(message: String) {
        content.removeAllViews()
        ui.add(content, ui.text(message), 0)
    }
}
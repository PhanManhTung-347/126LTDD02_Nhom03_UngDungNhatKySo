package com.example.nhom03_nhatkyso.feature.admin.pages

import android.text.InputFilter
import android.view.Gravity
import android.widget.ImageView
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.auth.SessionNavigator
import com.example.nhom03_nhatkyso.feature.admin.*

class AdminOtpFragment : AdminPageFragment(R.layout.fragment_admin_otp) {
    override val needsData = false
    override fun render(snapshot: AdminSnapshot?) {
        content.removeAllViews()
        val icon = ImageView(requireContext()).apply {
            setImageResource(R.drawable.ic_nks_lock)
            setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8))
            background = ui.shape(AdminColors.soft, 12)
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        content.addView(icon, android.widget.LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)))
        ui.heading(content, "Xác nhận đó là bạn",
            "Tài khoản quản trị cần thêm một bước xác nhận trước khi vào hệ thống.")
        val code = ui.field(content, "Mã xác thực 6 số", number = true).apply {
            filters = arrayOf(InputFilter.LengthFilter(6))
            gravity = Gravity.CENTER
            textSize = 22f
            letterSpacing = 0.2f
            isSaveEnabled = false
            if (android.os.Build.VERSION.SDK_INT >= 26)
                importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
        }
        ui.action(content, "Xác nhận đăng nhập") { vm.otp(code.text.toString()) }
        val note = ui.card(content, AdminColors.soft)
        ui.add(note, ui.text("Mã xác thực", 14f, AdminColors.navy, true), 0)
        ui.add(
            note,
            ui.text(
                "Nhập mã 6 số do máy chủ cấp. Khi thử ở chế độ demo, mã hiển thị trong console của backend.",
                12f,
                AdminColors.secondary
            )
        )
        ui.action(content, "Quay lại đăng nhập", AdminColors.soft) {
            SessionNavigator.logout(requireActivity())
        }.setTextColor(AdminColors.navy)
    }
}
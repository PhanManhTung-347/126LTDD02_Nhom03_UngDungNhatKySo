package com.example.nhom03_nhatkyso.feature.admin.pages

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.AdminActivity
import com.example.nhom03_nhatkyso.feature.admin.AdminColors
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import com.example.nhom03_nhatkyso.feature.admin.AdminUi
import com.example.nhom03_nhatkyso.feature.admin.AdminViewModel

abstract class AdminPageFragment(
    @LayoutRes private val layoutId: Int
) : Fragment(layoutId) {

    protected val vm: AdminViewModel by activityViewModels()
    protected val host: AdminActivity get() = requireActivity() as AdminActivity
    protected val ui: AdminUi get() = AdminUi(requireContext())
    protected val content: LinearLayout
        get() = requireView().findViewById(R.id.adminPageContent)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        applyPageStyle(view)
        onPageReady(view)

        if (!needsData) {
            render(null)
            return
        }

        vm.data.observe(viewLifecycleOwner) { snapshot ->
            if (snapshot == null) {
                content.removeAllViews()
                ui.add(content, ui.text("Đang tải dữ liệu quản trị…"), 0)
            } else {
                render(snapshot)
            }
        }
    }

    protected open val needsData: Boolean = true
    protected open fun onPageReady(view: View) = Unit
    protected abstract fun render(snapshot: AdminSnapshot?)

    protected fun showMissing() {
        content.removeAllViews()
        val panel = ui.card(content)
        ui.heading(
            panel,
            "Không tìm thấy bản ghi",
            "Hãy quay lại danh sách để tải dữ liệu mới nhất."
        )
    }

    private fun applyPageStyle(view: View) {
        view.setBackgroundColor(AdminColors.page)

        val lead = view.findViewById<TextView>(R.id.adminPageLead) ?: return
        val parent = lead.parent as? LinearLayout ?: return
        val index = parent.indexOfChild(lead)
        val oldDescription = parent.getChildAt(index + 1) as? TextView
        val header = headerForLayout() ?: return

        lead.visibility = View.GONE
        oldDescription?.visibility = View.GONE

        parent.addView(
            ui.pageHeader(
                header.title,
                header.subtitle,
                header.icon,
                header.accent,
                header.dark
            ),
            index,
            LinearLayout.LayoutParams(-1, -2)
        )
    }

    private data class Header(
        val title: String,
        val subtitle: String,
        val icon: Int,
        val accent: Int = AdminColors.teal,
        val dark: Boolean = false
    )

    private fun headerForLayout(): Header? = when (layoutId) {
        R.layout.fragment_admin_dashboard -> Header(
            "Vận hành hôm nay",
            "Tài khoản, phiên đăng nhập và sao lưu.",
            R.drawable.admin_ic_home,
            dark = true
        )
        R.layout.fragment_admin_users -> Header(
            "Tài khoản người dùng",
            "Tìm tài khoản và kiểm tra trạng thái truy cập.",
            R.drawable.admin_ic_user
        )
        R.layout.fragment_admin_user_detail -> Header(
            "Hồ sơ tài khoản",
            "Thông tin đăng ký, bản sao lưu và các phiên đăng nhập.",
            R.drawable.admin_ic_user
        )
        R.layout.fragment_admin_device_detail -> Header(
            "Phiên đăng nhập",
            "Xem thông tin thiết bị và trạng thái của phiên.",
            R.drawable.ic_nks_settings_lock
        )
        R.layout.fragment_admin_backups -> Header(
            "Sao lưu cloud",
            "Lọc phiên bản theo trạng thái và kiểm tra các bản lỗi.",
            R.drawable.admin_ic_upload,
            dark = true
        )
        R.layout.fragment_admin_backup_detail -> Header(
            "Thông tin phiên bản",
            "Xem thời điểm, dung lượng và kết quả sao lưu.",
            R.drawable.admin_ic_upload
        )
        R.layout.fragment_admin_history -> Header(
            "Lịch sử của tài khoản",
            "Tra cứu các phiên bản đã lưu của người dùng.",
            R.drawable.admin_ic_upload
        )
        R.layout.fragment_admin_stats -> Header(
            "Tình hình sử dụng",
            "Theo dõi hoạt động và kết quả sao lưu theo kỳ.",
            R.drawable.admin_ic_chart,
            accent = AdminColors.violet
        )
        R.layout.fragment_admin_system -> Header(
            "Quản trị và bảo mật",
            "Chính sách sao lưu, nhật ký thao tác và mật khẩu.",
            R.drawable.admin_ic_settings,
            dark = true
        )
        R.layout.fragment_admin_config -> Header(
            "Chính sách sao lưu",
            "Thiết lập hạn mức, thời gian lưu và ngưỡng cảnh báo.",
            R.drawable.admin_ic_settings
        )
        R.layout.fragment_admin_audit -> Header(
            "Lịch sử thao tác",
            "Tìm theo mã thao tác hoặc đối tượng.",
            R.drawable.ic_nks_ai_book,
            accent = AdminColors.violet
        )
        R.layout.fragment_admin_audit_detail -> Header(
            "Thông tin sự kiện",
            "Xem thời điểm, tài khoản thực hiện và đối tượng.",
            R.drawable.ic_nks_ai_book,
            accent = AdminColors.violet
        )
        R.layout.fragment_admin_password -> Header(
            "Bảo mật tài khoản",
            "Cập nhật mật khẩu của tài khoản quản trị.",
            R.drawable.ic_nks_settings_lock
        )
        R.layout.fragment_admin_otp -> Header(
            "Xác minh đăng nhập",
            "Nhập mã OTP để vào khu vực quản trị.",
            R.drawable.ic_nks_settings_lock,
            dark = true
        )
        R.layout.fragment_admin_login -> Header(
            "Đăng nhập quản trị",
            "Dùng tài khoản quản trị của Nhật Ký Số.",
            R.drawable.admin_ic_user,
            dark = true
        )
        R.layout.fragment_admin_recover -> Header(
            "Khôi phục truy cập",
            "Làm theo hướng dẫn để lấy lại quyền truy cập.",
            R.drawable.ic_nks_settings_lock
        )
        else -> null
    }
}
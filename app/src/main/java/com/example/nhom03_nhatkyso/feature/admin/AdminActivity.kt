package com.example.nhom03_nhatkyso.feature.admin

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.databinding.ActivityAdminBinding
import com.example.nhom03_nhatkyso.feature.admin.pages.*

/** Chỉ quản lý chrome, điều hướng và dialog; nội dung nằm trong từng Fragment. */
class AdminActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAdminBinding
    private val vm: AdminViewModel by viewModels()
    private var currentRoute: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as com.example.nhom03_nhatkyso.NhatKySoApplication).container.session =
            com.example.nhom03_nhatkyso.domain.model.UserSession(
                "admin.demo", "Quản trị viên", DemoAdminAuth.EMAIL,
                com.example.nhom03_nhatkyso.domain.model.UserRole.ADMIN, isLocal = true)
        if (!AdminDemoAccess.allowed(this)) {
            com.example.nhom03_nhatkyso.feature.auth.SessionNavigator.logout(this)
            return
        }
        enableEdgeToEdge()
        binding = ActivityAdminBinding.inflate(layoutInflater)
        setContentView(binding.root)
        WindowInsetsControllerCompat(window, binding.root).isAppearanceLightStatusBars = true
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            binding.a16Nav.isVisible = ime.bottom == 0 && !isAuth(vm.route.value.orEmpty())
            insets
        }
        binding.a16Back.setOnClickListener { back() }
        binding.a16Message.setOnClickListener { vm.clearMessage() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = back()
        })
        vm.route.observe(this) { showRoute(it) }
        vm.message.observe(this) {
            binding.a16Message.text = it
            binding.a16Message.isVisible = !it.isNullOrBlank()
        }
        vm.busy.observe(this) {
            binding.a16Busy.isVisible = it
            binding.a16Back.isEnabled = !it
        }
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) vm.route.value?.let { if (it != currentRoute) showRoute(it) }
    }

    private fun back() {
        if (!vm.back()) {
            if (vm.route.value == "otp") {
                com.example.nhom03_nhatkyso.feature.auth.SessionNavigator.logout(this)
            } else if (vm.route.value != "dashboard") vm.go("dashboard", true)
            else moveTaskToBack(true)
        }
    }

    fun confirm(kind: String, target: String, title: String, body: String,
                danger: Boolean = false, hint: String = "", value: String = "", confirm: String = "Xác nhận") {
        if (supportFragmentManager.isStateSaved || vm.busy.value == true ||
            supportFragmentManager.findFragmentByTag("a16_confirm") != null) return
        AdminConfirmDialog.create(kind, target, title, body, danger, hint, value, confirm)
            .show(supportFragmentManager, "a16_confirm")
    }

    private fun isAuth(route: String) = route in listOf("login", "otp", "recover")

    private fun showRoute(route: String) {
        if (route == "login" || route == "recover") {
            com.example.nhom03_nhatkyso.feature.auth.SessionNavigator.logout(this)
            return
        }
        if (supportFragmentManager.isStateSaved) return
        val section = route.substringBefore('/')
        val detail = section !in listOf("login", "dashboard", "users", "backups", "stats", "system")
        binding.a16Back.isVisible = detail
        binding.a16Title.text = when (section) {
            "login" -> "NhậtKýSố"
            "otp" -> "Xác thực"
            "recover" -> "Khôi phục truy cập"
            "dashboard" -> "Tổng quan"
            "users" -> "Tài khoản"
            "user" -> "Chi tiết tài khoản"
            "device" -> "Thiết bị liên kết"
            "backups" -> "Sao lưu cloud"
            "backup" -> "Chi tiết sao lưu"
            "history" -> "Lịch sử bản sao lưu"
            "stats" -> "Thống kê"
            "config" -> "Cấu hình sao lưu"
            "audit" -> "Nhật ký quản trị"
            "auditDetail" -> "Chi tiết nhật ký"
            "password" -> "Đổi mật khẩu"
            else -> "Hệ thống"
        }
        binding.a16Title.textSize = 21f
        binding.a16Title.setTextColor(AdminColors.ink)
        binding.a16Host.setBackgroundColor(AdminColors.background)
        binding.a16Nav.isVisible = !isAuth(route) &&
                ViewCompat.getRootWindowInsets(binding.root)?.isVisible(WindowInsetsCompat.Type.ime()) != true
        if (isAuth(route)) {
            (supportFragmentManager.findFragmentByTag("a16_confirm") as?
                    androidx.fragment.app.DialogFragment)?.dismiss()
        }
        renderNav(route)
        if (route != currentRoute) {
            // Không đưa dữ liệu nhạy cảm vào Bundle: chỉ truyền ID trong route.
            supportFragmentManager.beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.a16Host, page(route), route)
                .commit()
            currentRoute = route
        }
    }

    private fun page(route: String): Fragment = when (route.substringBefore('/')) {
        "login" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "otp" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "recover" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "dashboard" -> AdminDashboardFragment()
        "users" -> AdminUsersFragment()
        "user" -> AdminUserDetailFragment()
        "device" -> AdminDeviceDetailFragment()
        "backups" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "backup" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "history" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "stats" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "system" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "config" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "audit" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "auditDetail" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        "password" -> com.example.nhom03_nhatkyso.core.ui.PendingFeatureFragment()
        else -> AdminDashboardFragment()
    }

    private fun renderNav(route: String) {
        binding.a16Nav.removeAllViews()
        if (isAuth(route)) return
        val section = route.substringBefore('/')
        val selected = when (section) {
            "user", "device" -> "users"
            "backup", "history" -> "backups"
            "config", "audit", "auditDetail", "password" -> "system"
            else -> section
        }
        val ui = AdminUi(this)
        listOf(Triple("dashboard", "Tổng quan", R.drawable.admin_ic_home),
            Triple("users", "Tài khoản", R.drawable.admin_ic_user),
            Triple("backups", "Sao lưu", R.drawable.admin_ic_upload),
            Triple("stats", "Thống kê", R.drawable.admin_ic_chart),
            Triple("system", "Hệ thống", R.drawable.admin_ic_settings)).forEach { (key, label, icon) ->
            val tab = ui.column().apply {
                gravity = Gravity.CENTER
                minimumHeight = ui.dp(64)
                setPadding(ui.dp(1), ui.dp(5), ui.dp(1), ui.dp(5))
                isSelected = key == selected
                contentDescription = "$label${if (isSelected) ", đang chọn" else ""}"
                isFocusable = true
                setOnClickListener { vm.go(key, root = true) }
            }
            val pill = ui.row().apply {
                gravity = Gravity.CENTER
                background = ui.shape(if (key == selected) AdminColors.navy else android.graphics.Color.TRANSPARENT, 14)
            }
            pill.addView(ImageView(this).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(if (key == selected) android.graphics.Color.WHITE else AdminColors.secondary)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)))
            tab.addView(pill, LinearLayout.LayoutParams(ui.dp(48), ui.dp(34)))
            tab.addView(ui.text(label, 10f, if (key == selected) AdminColors.navy else AdminColors.secondary,
                key == selected).apply { gravity = Gravity.CENTER; setSingleLine(true) },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
            binding.a16Nav.addView(tab, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }
}

package com.example.nhom03_nhatkyso.feature.admin

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.PolishUi
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

object AdminColors {
    val navy = PolishUi.navy
    val ink = PolishUi.ink
    val secondary = PolishUi.muted
    val line = PolishUi.line
    val soft = PolishUi.soft
    val green = PolishUi.teal
    val red = PolishUi.rose
    val violet = Color.rgb(110, 92, 169)
    val amber = Color.rgb(157, 108, 30)
    val background = PolishUi.background
}
data class AdminChartPoint(val label: String, val value: Int)

/** Compatible with all existing admin pages: signatures and callbacks are preserved. */
class AdminUi(val context: Context) {
    private val ui = PolishUi(context)
    fun dp(n: Int) = ui.dp(n)
    fun shape(color: Int, radius: Int = 20, stroke: Boolean = false) =
        ui.shape(color, radius, if (stroke) AdminColors.line else null)
    fun column() = ui.column()
    fun row() = ui.row()
    fun add(parent: LinearLayout, view: View, top: Int = 12) = ui.add(parent, view, top)
    fun text(value: String, size: Float = 15f, color: Int = AdminColors.ink, bold: Boolean = false) =
        ui.text(value, size, bold, color)

    fun heading(parent: LinearLayout, title: String, subtitle: String = "") {
        add(parent, text(title, 27f, AdminColors.ink, true), 0)
        if (subtitle.isNotBlank()) add(parent, text(subtitle, 13f, AdminColors.secondary), 8)
    }
    fun card(parent: LinearLayout, color: Int = Color.WHITE): LinearLayout = column().also {
        it.background = shape(color, 22)
        it.setPadding(dp(20), dp(20), dp(20), dp(20))
        it.elevation = 0f
        add(parent, it, 16)
    }
    fun hero(parent: LinearLayout, title: String, body: String): LinearLayout = card(parent, AdminColors.navy).also {
        it.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(AdminColors.navy, Color.rgb(24, 91, 103))).apply { cornerRadius = dp(24).toFloat() }
        val icon = ui.icon(R.drawable.admin_ic_home, Color.WHITE, Color.argb(25, 255, 255, 255), 42)
        it.addView(icon)
        add(it, text(title, 23f, Color.WHITE, true), 16)
        add(it, text(body, 13f, Color.rgb(220, 235, 242)), 9)
    }
    fun button(label: String, color: Int = AdminColors.navy, action: () -> Unit): MaterialButton =
        ui.button(label, onClick = action).apply {
            val light = color == AdminColors.soft || color == Color.WHITE
            ui.styleButton(this, !light, if (light) AdminColors.navy else Color.WHITE, color)
        }
    fun action(parent: LinearLayout, label: String, color: Int = AdminColors.navy, block: () -> Unit) =
        button(label, color, block).also { add(parent, it, 12) }
    fun chip(label: String, selected: Boolean, onClick: () -> Unit) = button(
        label, if (selected) AdminColors.navy else Color.WHITE, onClick).apply {
        minHeight = dp(44); minimumHeight = dp(44); cornerRadius = dp(14); textSize = 12f
        setTextColor(if (selected) Color.WHITE else AdminColors.secondary)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        strokeWidth = if (selected) 0 else dp(1).coerceAtLeast(1)
        strokeColor = ColorStateList.valueOf(AdminColors.line)
    }
    private fun metricIcon(label: String) = when {
        label.contains("thiết bị", true) -> R.drawable.ic_polish_photo
        label.contains("lỗi", true) -> R.drawable.ic_nks_notice_warning
        label.contains("dung", true) || label.contains("MB") || label.contains("sao lưu", true) -> R.drawable.admin_ic_upload
        else -> R.drawable.admin_ic_user
    }
    fun metric(parent: LinearLayout, value: String, label: String, color: Int) {
        val box = card(parent)
        box.addView(ui.icon(metricIcon(label), color,
            Color.argb(18, Color.red(color), Color.green(color), Color.blue(color)), 38))
        add(box, text(value, 24f, AdminColors.ink, true), 14)
        add(box, text(label, 11f, AdminColors.secondary), 7)
    }
    fun pair(parent: LinearLayout, a: Triple<String, String, Int>, b: Triple<String, String, Int>) {
        val r = row().apply { gravity = Gravity.TOP }
        val left = column(); val right = column()
        r.addView(left, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        r.addView(right, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        metric(left, a.first, a.second, a.third); metric(right, b.first, b.second, b.third)
        add(parent, r, 0)
    }
    fun item(parent: LinearLayout, title: String, subtitle: String, onClick: () -> Unit) {
        val warning = subtitle.contains("thất bại", true) || subtitle.contains("đã khóa", true) || subtitle.contains("lỗi", true)
        val accent = if (warning) AdminColors.red else AdminColors.green
        val icon = when {
            title.contains("mật khẩu", true) || title.contains("khóa", true) -> R.drawable.ic_polish_lock
            title.contains("sao lưu", true) || subtitle.contains("MB") -> R.drawable.admin_ic_upload
            title.contains("nhật ký", true) -> R.drawable.ic_polish_write
            title.contains("cấu hình", true) -> R.drawable.admin_ic_settings
            else -> R.drawable.admin_ic_user
        }
        val outer = row().apply {
            background = shape(Color.WHITE, 20)
            setPadding(dp(16), dp(16), dp(14), dp(16)); minimumHeight = dp(88)
            ui.ripple(this); setOnClickListener { onClick() }
            contentDescription = "$title. $subtitle. Mở chi tiết."
        }
        outer.addView(ui.icon(icon, accent, if (warning) PolishUi.roseSoft else AdminColors.soft, 44))
        val labels = column().apply {
            add(this, text(title, 14f, AdminColors.ink, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }, 0)
            if (subtitle.isNotBlank()) add(this, text(subtitle, 12f, AdminColors.secondary).apply { maxLines = 3; ellipsize = TextUtils.TruncateAt.END }, 6)
        }
        outer.addView(labels, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12); marginEnd = dp(10) })
        outer.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_nks_next); imageTintList = ColorStateList.valueOf(AdminColors.secondary)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(18), dp(18)))
        add(parent, outer, 10)
    }
    fun badge(parent: LinearLayout, label: String, color: Int = AdminColors.green) {
        parent.addView(text(label, 10f, color, true).apply {
            background = shape(Color.argb(20, Color.red(color), Color.green(color), Color.blue(color)), 100)
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8); bottomMargin = dp(12) })
    }
    fun field(parent: LinearLayout, label: String, value: String = "", password: Boolean = false,
              number: Boolean = false): EditText {
        val box = TextInputLayout(context).apply {
            hint = label; boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            boxBackgroundColor = Color.WHITE; boxStrokeColor = AdminColors.green
            defaultHintTextColor = ColorStateList.valueOf(AdminColors.secondary)
            setBoxCornerRadii(dp(16).toFloat(), dp(16).toFloat(), dp(16).toFloat(), dp(16).toFloat())
            typeface = ResourcesCompat.getFont(context, R.font.inter_regular)
            if (password) endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        }
        val edit = TextInputEditText(context).apply {
            textSize = 14f; minHeight = dp(56); setTextColor(AdminColors.ink)
            inputType = when {
                password -> android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                number -> android.text.InputType.TYPE_CLASS_NUMBER
                else -> android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            setPadding(dp(16), dp(16), dp(16), dp(16)); setText(value)
            typeface = ResourcesCompat.getFont(context, R.font.inter_regular); isSaveEnabled = false
        }
        box.addView(edit, LinearLayout.LayoutParams(-1, -2)); add(parent, box, 14)
        return edit
    }
    fun activityChart(parent: LinearLayout, title: String, caption: String, points: List<AdminChartPoint>) {
        if (points.isEmpty()) return
        val panel = card(parent)
        add(panel, text(title, 17f, AdminColors.ink, true), 0)
        add(panel, text(caption, 12f, AdminColors.secondary), 6)
        val maximum = points.maxOf { it.value }.coerceAtLeast(1)
        val chart = row().apply { gravity = Gravity.BOTTOM }
        points.forEachIndexed { index, point ->
            val col = column().apply { gravity = Gravity.CENTER_HORIZONTAL }
            col.addView(text(point.value.toString(), 10f, AdminColors.secondary).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2))
            val plot = FrameLayout(context)
            col.addView(plot, LinearLayout.LayoutParams(-1, dp(104)).apply { topMargin = dp(6) })
            val track = View(context).apply { background = shape(PolishUi.background, 8) }
            plot.addView(track, FrameLayout.LayoutParams(dp(20), dp(100), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
            val height = if (point.value == 0) dp(3) else dp(100) * point.value / maximum
            plot.addView(View(context).apply {
                background = shape(if (index == points.lastIndex) AdminColors.navy else Color.rgb(115, 183, 172), 8)
                contentDescription = "${point.label}: ${point.value} người dùng"
            }, FrameLayout.LayoutParams(dp(20), height, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
            col.addView(text(point.label, 9f, AdminColors.secondary).apply {
                gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            chart.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        }
        add(panel, chart, 20)
    }
}

package com.example.nhom03_nhatkyso.core.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.nhom03_nhatkyso.R
import com.google.android.material.button.MaterialButton

/** Shared visual helpers only. Does not read or mutate application data. */
class PolishUi(val context: Context) {
    companion object {
        val navy = Color.rgb(32, 54, 93)
        val ink = Color.rgb(32, 50, 77)
        val muted = Color.rgb(95, 112, 135)
        val teal = Color.rgb(21, 118, 114)
        val soft = Color.rgb(233, 245, 242)
        val background = Color.rgb(246, 248, 252)
        val line = Color.rgb(232, 237, 244)
        val rose = Color.rgb(185, 66, 97)
        val roseSoft = Color.rgb(255, 240, 243)
    }
    fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
    fun shape(color: Int, radius: Int = 20, border: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        border?.let { setStroke(dp(1).coerceAtLeast(1), it) }
    }
    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    fun row() = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
    }
    fun text(value: String, size: Float = 14f, bold: Boolean = false, color: Int = ink) = TextView(context).apply {
        text = value; textSize = size; setTextColor(color); includeFontPadding = false
        typeface = ResourcesCompat.getFont(context, if (bold) R.font.inter_semibold else R.font.inter_regular)
        setLineSpacing(dp(3).toFloat(), 1f)
    }
    fun add(parent: LinearLayout, child: View, top: Int = 0) {
        parent.addView(child, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
    }
    fun icon(res: Int, color: Int = teal, surface: Int = soft, size: Int = 44) = ImageView(context).apply {
        setImageResource(res); imageTintList = ColorStateList.valueOf(color)
        background = shape(surface, 14)
        setPadding(dp(11), dp(11), dp(11), dp(11))
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    fun ripple(view: View) {
        view.foreground = android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(Color.argb(18, 21, 118, 114)), null, shape(Color.WHITE, 18))
        view.clipToOutline = true
        view.isClickable = true; view.isFocusable = true
    }
    fun button(label: String, primary: Boolean = true, onClick: () -> Unit): MaterialButton =
        MaterialButton(context).apply {
            text = label; styleButton(this, primary)
            setOnClickListener { onClick() }
        }
    fun styleButton(button: MaterialButton, primary: Boolean = true, foreground: Int? = null, surface: Int? = null) {
        val fg = foreground ?: if (primary) Color.WHITE else navy
        button.apply {
            isAllCaps = false; textSize = 14f
            typeface = ResourcesCompat.getFont(context, R.font.inter_semibold)
            minHeight = dp(52); minimumHeight = dp(52)
            insetTop = 0; insetBottom = 0; cornerRadius = dp(16)
            backgroundTintList = ColorStateList.valueOf(surface ?: if (primary) navy else Color.rgb(239, 243, 249))
            setTextColor(fg); iconTint = ColorStateList.valueOf(fg)
            iconSize = dp(18); iconPadding = dp(8); strokeWidth = 0
            rippleColor = ColorStateList.valueOf(if (primary) Color.argb(35, 255, 255, 255) else Color.argb(18, 32, 54, 93))
            elevation = 0f; stateListAnimator = null; maxLines = 2
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
    }
    fun choice(title: String, description: String, iconRes: Int, selected: Boolean, enabled: Boolean = true,
               multiple: Boolean = false, onClick: () -> Unit): LinearLayout {
        val outer = row().apply {
            background = shape(if (selected) soft else Color.WHITE, 18, if (selected) teal else line)
            setPadding(dp(14), dp(14), dp(14), dp(14)); minimumHeight = dp(78)
            isEnabled = enabled; alpha = if (enabled) 1f else .45f
            if (enabled) { ripple(this); setOnClickListener { onClick() } }
            contentDescription = "$title. $description. ${if (selected) "Đã chọn" else "Chưa chọn"}"
            isSelected = selected
        }
        outer.addView(icon(iconRes, if (selected) teal else muted,
            if (selected) Color.WHITE else background, 40))
        val labels = column().apply {
            add(this, text(title, 14f, true, if (selected) teal else ink))
            if (description.isNotBlank()) add(this, text(description, 12f, false, muted), 4)
        }
        outer.addView(labels, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginStart = dp(12); marginEnd = dp(10)
        })
        val mark = ImageView(context).apply {
            background = shape(if (selected) teal else Color.WHITE, if (multiple) 6 else 100,
                if (selected) teal else Color.rgb(200, 210, 224))
            if (selected) { setImageResource(R.drawable.ic_polish_check); imageTintList = ColorStateList.valueOf(Color.WHITE) }
            setPadding(dp(4), dp(4), dp(4), dp(4))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        outer.addView(mark, LinearLayout.LayoutParams(dp(24), dp(24)))
        return outer
    }
}

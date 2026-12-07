package com.example.nhom03_nhatkyso.feature.admin

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.ui.PolishUi
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

object AdminColors {
    val page = PolishUi.background
    val background = page
    val navy = PolishUi.navy
    val ink = Color.rgb(34, 53, 72)
    val secondary = Color.rgb(74, 94, 113)
    val line = Color.rgb(214, 226, 232)
    val soft = Color.rgb(226, 242, 240)
    val teal = PolishUi.teal
    val green = Color.rgb(33, 112, 83)
    val red = Color.rgb(164, 50, 65)
    val violet = Color.rgb(93, 65, 155)
    val amber = Color.rgb(132, 88, 18)
}

data class AdminChartPoint(val label: String, val value: Int)

class AdminUi(val context: Context) {

    fun dp(n: Int) = context.dp(n)

    fun shape(color: Int, radius: Int = 16, stroke: Boolean = false) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke) setStroke(dp(1), AdminColors.line)
        }

    private fun tint(color: Int, alpha: Int) = Color.argb(
        alpha, Color.red(color), Color.green(color), Color.blue(color)
    )

    private fun gradient(start: Int, end: Int, radius: Int) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
            cornerRadius = dp(radius).toFloat()
        }

    fun feedback(radius: Int = 16) = RippleDrawable(
        ColorStateList.valueOf(tint(AdminColors.teal, 32)),
        null,
        shape(Color.WHITE, radius)
    )

    fun column() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    fun row() = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun add(parent: LinearLayout, view: View, top: Int = 12) {
        parent.addView(view, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(top)
        })
    }

    fun text(
        value: String,
        size: Float = 15f,
        color: Int = AdminColors.ink,
        bold: Boolean = false
    ) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = ResourcesCompat.getFont(
            context,
            if (bold) R.font.be_vietnam_pro_semibold else R.font.be_vietnam_pro_regular
        )
        setLineSpacing(dp(3).toFloat(), 1f)
    }

    fun heading(parent: LinearLayout, title: String, subtitle: String = "") {
        val titleView = text(title, 20f, AdminColors.navy, true)
        ViewCompat.setAccessibilityHeading(titleView, true)
        add(parent, titleView, 0)
        if (subtitle.isNotBlank()) {
            add(parent, text(subtitle, 13f, AdminColors.secondary), 4)
        }
    }

    fun pageHeader(title: String, subtitle: String, icon: Int, accent: Int, dark: Boolean) =
        row().apply {
            background = if (dark) {
                gradient(AdminColors.navy, AdminColors.teal, 24)
            } else {
                shape(Color.WHITE, radius = 24, stroke = true)
            }
            setPadding(dp(16), dp(16), dp(16), dp(16))

            val foregroundColor = if (dark) Color.WHITE else accent
            val iconView = ImageView(context).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(foregroundColor)
                background = shape(tint(foregroundColor, 25), 16)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(iconView, LinearLayout.LayoutParams(dp(50), dp(50)))

            val labels = column()
            val titleView = text(
                title, 21f, if (dark) Color.WHITE else AdminColors.navy, true
            )
            ViewCompat.setAccessibilityHeading(titleView, true)
            add(labels, titleView, 0)
            add(
                labels,
                text(
                    subtitle, 13f,
                    if (dark) Color.rgb(228, 246, 246) else AdminColors.secondary
                ),
                4
            )

            addView(labels, LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = dp(12)
            })
        }

    fun card(parent: LinearLayout, color: Int = Color.WHITE): LinearLayout =
        column().also {
            it.background = shape(color, radius = 20, stroke = color == Color.WHITE)
            it.setPadding(dp(16), dp(14), dp(16), dp(14))
            add(parent, it, 14)
        }

    fun hero(parent: LinearLayout, title: String, body: String): LinearLayout =
        card(parent, AdminColors.navy).also {
            it.background = gradient(AdminColors.navy, AdminColors.teal, 22)
            add(it, text(title, 18f, Color.WHITE, true), 0)
            add(it, text(body, 14f, Color.rgb(228, 246, 246)), 6)
        }

    fun button(
        label: String,
        color: Int = AdminColors.navy,
        action: () -> Unit
    ) = MaterialButton(context).apply {
        val foregroundColor = if (color == AdminColors.soft) AdminColors.teal else Color.WHITE
        text = label
        isAllCaps = false
        textSize = 14f
        typeface = ResourcesCompat.getFont(context, R.font.be_vietnam_pro_semibold)
        minHeight = dp(50)
        minimumHeight = dp(50)
        maxLines = 3
        cornerRadius = dp(15)
        insetTop = 0
        insetBottom = 0
        setPadding(dp(12), dp(8), dp(12), dp(8))

        val states = arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf())
        backgroundTintList = ColorStateList(
            states, intArrayOf(AdminColors.line, color)
        )
        setTextColor(ColorStateList(states, intArrayOf(AdminColors.secondary, foregroundColor)))
        rippleColor = ColorStateList.valueOf(tint(foregroundColor, 44))
        setOnClickListener { action() }
    }

    fun action(
        parent: LinearLayout,
        label: String,
        color: Int = AdminColors.navy,
        block: () -> Unit
    ) = button(label, color, block).also { add(parent, it) }

    fun chip(label: String, selected: Boolean, onClick: () -> Unit) =
        button(label, if (selected) AdminColors.teal else AdminColors.soft, onClick).apply {
            isSelected = selected
            minHeight = dp(48)
            minimumHeight = dp(48)
            cornerRadius = dp(24)
            textSize = 13f
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }

    fun metric(parent: LinearLayout, value: String, label: String, color: Int) {
        val box = card(parent)
        box.minimumHeight = dp(104)
        val accent = View(context).apply { background = shape(color, 3) }
        box.addView(accent, LinearLayout.LayoutParams(dp(24), dp(4)))
        val size = if (value.length > 14) 19f else 28f
        add(box, text(value, size, color, true), 6)
        add(box, text(label, 13f, AdminColors.secondary), 2)
    }

    fun pair(
        parent: LinearLayout,
        a: Triple<String, String, Int>,
        b: Triple<String, String, Int>
    ) {
        val pairRow = row().apply { gravity = Gravity.TOP }
        val left = column()
        val right = column()

        pairRow.addView(left, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginEnd = dp(5)
        })
        pairRow.addView(right, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginStart = dp(5)
        })

        metric(left, a.first, a.second, a.third)
        metric(right, b.first, b.second, b.third)
        add(parent, pairRow, 0)
    }

    fun item(parent: LinearLayout, title: String, subtitle: String, onClick: () -> Unit) {
        val outer = row().apply {
            background = shape(Color.WHITE, radius = 18, stroke = true)
            foreground = feedback(18)
            minimumHeight = dp(72)
            setPadding(dp(14), dp(11), dp(12), dp(11))
            isFocusable = true
            contentDescription = listOf(title, subtitle)
                .filter { it.isNotBlank() }
                .joinToString(". ")
            setOnClickListener { onClick() }
        }

        val labels = column()
        labels.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        add(labels, text(title, 14f, AdminColors.navy, true), 0)
        if (subtitle.isNotBlank()) {
            add(labels, text(subtitle, 13f, AdminColors.secondary), 3)
        }
        outer.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))

        val arrow = ImageView(context).apply {
            setImageResource(R.drawable.ic_nks_next)
            imageTintList = ColorStateList.valueOf(AdminColors.teal)
            background = shape(AdminColors.soft, 12)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        outer.addView(arrow, LinearLayout.LayoutParams(dp(34), dp(34)).apply {
            marginStart = dp(10)
        })
        add(parent, outer, 10)
    }

    fun badge(parent: LinearLayout, label: String, color: Int = AdminColors.green) {
        val badge = text(label, 12f, color, true).apply {
            background = shape(tint(color, 22), 12)
            setPadding(dp(10), dp(5), dp(10), dp(5))
        }
        parent.addView(badge, LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(7)
        })
    }

    fun field(
        parent: LinearLayout,
        label: String,
        value: String = "",
        password: Boolean = false,
        number: Boolean = false
    ): EditText {
        val box = TextInputLayout(context).apply {
            hint = label
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            setBoxBackgroundColor(Color.WHITE)
            setBoxStrokeColor(AdminColors.teal)
            val radius = dp(15).toFloat()
            setBoxCornerRadii(radius, radius, radius, radius)
            if (password) endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        }

        val edit = TextInputEditText(context).apply {
            textSize = 14f
            minHeight = dp(54)
            setTextColor(AdminColors.ink)
            inputType = when {
                password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                number -> InputType.TYPE_CLASS_NUMBER
                else -> InputType.TYPE_CLASS_TEXT
            }
            typeface = ResourcesCompat.getFont(context, R.font.be_vietnam_pro_regular)
            setText(value)
            isSaveEnabled = false
        }

        box.addView(edit, LinearLayout.LayoutParams(-1, -2))
        add(parent, box, 13)
        return edit
    }

    fun activityChart(
        parent: LinearLayout,
        title: String,
        caption: String,
        points: List<AdminChartPoint>
    ) {
        if (points.isEmpty()) return

        val panel = card(parent)
        heading(panel, title, caption)
        val maximum = points.maxOf { it.value }.coerceAtLeast(1)
        val chart = row().apply { gravity = Gravity.BOTTOM }

        points.forEachIndexed { index, point ->
            val highlight = index == points.lastIndex
            val color = if (highlight) AdminColors.navy else AdminColors.teal
            val barColumn = column().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                contentDescription = "${point.label}: ${point.value} tài khoản"
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            }

            val count = text(point.value.toString(), 12f, color, true).apply {
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            add(barColumn, count, 0)

            val plot = FrameLayout(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            barColumn.addView(plot, LinearLayout.LayoutParams(-1, dp(108)))

            if (point.value > 0) {
                val height = (dp(100) * point.value.toLong() / maximum)
                    .toInt().coerceAtLeast(dp(2))
                val bar = View(context).apply {
                    background = gradient(color, tint(color, 155), 7)
                }
                plot.addView(bar, FrameLayout.LayoutParams(
                    dp(20), height, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                ))
            }

            val label = text(point.label, 10f, AdminColors.secondary).apply {
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            add(barColumn, label, 5)
            chart.addView(barColumn, LinearLayout.LayoutParams(0, -2, 1f))
        }

        add(panel, chart, 15)
    }
}
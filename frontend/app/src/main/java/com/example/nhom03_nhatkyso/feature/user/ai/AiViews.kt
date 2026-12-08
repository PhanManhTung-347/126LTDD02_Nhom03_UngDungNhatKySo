package com.example.nhom03_nhatkyso.feature.user.ai

import com.example.nhom03_nhatkyso.core.ui.dp
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.widget.TextViewCompat
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.databinding.ViewAiActionBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView

internal class AiViews(val context: Context) {
    fun dp(value: Int) = context.dp(value)
    fun color(id: Int) = ContextCompat.getColor(context, id)
    fun background(id: Int, radius: Int) = GradientDrawable().apply {
        setColor(color(id)); cornerRadius = dp(radius).toFloat()
    }
    fun text(value: String, size: Int = 15, colorId: Int = R.color.nks_ink,
             bold: Boolean = false): MaterialTextView = MaterialTextView(context).apply {
        text = value; textSize = size.toFloat(); setTextColor(color(colorId))
        typeface = ResourcesCompat.getFont(context,
            if (bold) R.font.inter_semibold else if (size == 12) R.font.inter_medium else R.font.inter_regular)
        includeFontPadding = false
        val lineSp = when (size) { 24 -> 32; 18 -> 26; 14 -> 20; 12 -> 18; else -> 24 }
        TextViewCompat.setLineHeight(this, (lineSp * resources.displayMetrics.scaledDensity).toInt())
        layoutParams = LinearLayout.LayoutParams(-1, -2)
    }
    fun card(colorId: Int = R.color.nks_white, radius: Int = 16, padding: Int = 20) =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
            background = this@AiViews.background(colorId, radius)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
    fun append(parent: LinearLayout, view: View, gap: Int = 16) {
        parent.addView(view, LinearLayout.LayoutParams(-1, -2).apply {
            if (parent.childCount > 0) topMargin = dp(gap)
        })
    }
    fun hero(label: String, title: String, description: String) =
        card(R.color.nks_mood_sad_soft, 24).apply {
            append(this, text(label, 12, R.color.nks_stats_purple))
            append(this, text(title, 24, bold = true), 8)
            append(this, text(description, colorId = R.color.nks_secondary), 8)
        }
    fun note(value: String, mint: Boolean = false) =
        card(if (mint) R.color.nks_soft else R.color.nks_mood_sad_soft, padding = 16).apply {
            append(this, text(value, 12, R.color.nks_secondary))
        }
    fun button(label: String, action: () -> Unit) = MaterialButton(
        ContextThemeWrapper(context, R.style.Widget_Nks_Ai_Secondary), null, 0
    ).apply {
        text = label; isAllCaps = false; minHeight = dp(52)
        typeface = ResourcesCompat.getFont(context, R.font.inter_semibold)
        textSize = 14f; cornerRadius = dp(12)
        setTextColor(color(R.color.nks_ai_navy))
        backgroundTintList = android.content.res.ColorStateList.valueOf(color(R.color.nks_ai_soft))
        insetTop = 0; insetBottom = 0
        setOnClickListener { action() }
    }
    fun row(title: String, subtitle: String, icon: Int, selected: Boolean = false,
            action: () -> Unit): View {
        val b = ViewAiActionBinding.inflate(LayoutInflater.from(context))
        b.tvTitle.text = title; b.tvSubtitle.text = subtitle; b.icon.setImageResource(icon)
        b.root.background = background(if (selected) R.color.nks_mood_sad_soft else R.color.nks_white, 16)
        b.root.isSelected = selected
        b.root.setOnClickListener { action() }
        return b.root
    }
}
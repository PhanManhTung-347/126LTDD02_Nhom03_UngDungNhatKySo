package com.example.nhom03_nhatkyso.core.ui

import android.content.Context
import android.content.res.ColorStateList
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import com.example.nhom03_nhatkyso.R
import com.google.android.material.button.MaterialButton

/** Chỉ đổi cách hiển thị; giá trị cảm xúc lưu trong model vẫn là chữ cũ. */
object MoodPalette {
    private data class Tone(val icon: Int, val foreground: Int, val background: Int)

    private fun tone(name: String): Tone = when (name.trim()) {
        "Vui vẻ" -> Tone(R.drawable.ic_mood_happy, R.color.nks_mood_happy, R.color.nks_mood_happy_soft)
        "Bình yên" -> Tone(R.drawable.ic_mood_calm, R.color.nks_mood_calm, R.color.nks_mood_calm_soft)
        "Hào hứng" -> Tone(R.drawable.ic_mood_excited, R.color.nks_mood_excited, R.color.nks_mood_excited_soft)
        "Mệt mỏi" -> Tone(R.drawable.ic_mood_tired, R.color.nks_mood_tired, R.color.nks_mood_tired_soft)
        "Buồn" -> Tone(R.drawable.ic_mood_sad, R.color.nks_mood_sad, R.color.nks_mood_sad_soft)
        "Lo lắng" -> Tone(R.drawable.ic_mood_anxious, R.color.nks_mood_anxious, R.color.nks_mood_anxious_soft)
        else -> Tone(R.drawable.ic_mood_calm, R.color.nks_mood_calm, R.color.nks_mood_calm_soft)
    }

    fun icon(name: String): Int = tone(name).icon
    fun color(name: String): Int = tone(name).foreground
    fun surface(name: String): Int = tone(name).background

    fun decorate(button: MaterialButton, active: Boolean) {
        val context = button.context
        val name = button.text.toString()
        val spec = tone(name)
        val color = ContextCompat.getColor(context, spec.foreground)
        val fill = ContextCompat.getColor(context,
            if (active) spec.background else R.color.nks_white)
        button.isSelected = active
        button.backgroundTintList = ColorStateList.valueOf(fill)
        button.strokeWidth = px(context, if (active) 2 else 1)
        button.strokeColor = ColorStateList.valueOf(ContextCompat.getColor(context,
            if (active) spec.foreground else R.color.nks_line))
        button.setTextColor(if (active) color else ContextCompat.getColor(context, R.color.nks_ink))
        button.icon = AppCompatResources.getDrawable(context, spec.icon)
        button.iconTint = ColorStateList.valueOf(color)
        button.iconSize = px(context, 18)
        button.iconPadding = px(context, 3)
        button.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
        button.cornerRadius = px(context, 22)
        button.insetTop = 0
        button.insetBottom = 0
        button.textSize = 12f
        button.contentDescription = "$name, ${if (active) "đã chọn" else "chưa chọn"}"
        button.animate().scaleX(if (active) 1.02f else 1f)
            .scaleY(if (active) 1.02f else 1f).setDuration(160L).start()
    }

    private fun px(context: Context, dp: Int) =
        (dp * context.resources.displayMetrics.density + 0.5f).toInt()
}
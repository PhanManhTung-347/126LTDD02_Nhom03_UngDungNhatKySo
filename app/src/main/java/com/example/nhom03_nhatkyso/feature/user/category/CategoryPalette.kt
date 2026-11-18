package com.example.nhom03_nhatkyso.feature.user.category

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.domain.model.ActivityCategory

object CategoryPalette {
    fun emoji(key: String): String = when (key) {
        "sport" -> "🏃"; "book" -> "📚"; "work" -> "💼"; "game" -> "🎮"; "travel" -> "🧭"
        "music" -> "🎵"; "food" -> "🍲"; "heart" -> "💚"; "other" -> "📌"; else -> "✨"
    }
    fun iconLabel(key: String): String = when (key) {
        "sport" -> "Vận động"; "book" -> "Sách"; "work" -> "Công việc"; "game" -> "Giải trí"
        "travel" -> "Di chuyển"; "music" -> "Âm nhạc"; "food" -> "Ăn uống"; "heart" -> "Chăm sóc"
        "other" -> "Ghim"; else -> "Sáng tạo"
    }
    fun colorLabel(key: String): String = when (key) {
        "blue" -> "Xanh dương"; "violet" -> "Tím"; "rose" -> "Hồng"
        "amber" -> "Cam"; "slate" -> "Xám xanh"; else -> "Xanh ngọc"
    }
    fun colors(context: Context, key: String): Pair<Int, Int> {
        val ids = when (key) {
            "blue" -> R.color.nks_cat_blue to R.color.nks_cat_blue_soft
            "violet" -> R.color.nks_cat_violet to R.color.nks_cat_violet_soft
            "rose" -> R.color.nks_cat_rose to R.color.nks_cat_rose_soft
            "amber" -> R.color.nks_cat_amber to R.color.nks_cat_amber_soft
            "slate" -> R.color.nks_cat_slate to R.color.nks_cat_slate_soft
            else -> R.color.nks_cat_teal to R.color.nks_cat_teal_soft
        }
        return ContextCompat.getColor(context, ids.first) to ContextCompat.getColor(context, ids.second)
    }
    fun badge(view: TextView, category: ActivityCategory) {
        val (ink, soft) = colors(view.context, category.colorKey)
        view.text = emoji(category.iconKey)
        view.contentDescription = iconLabel(category.iconKey)
        view.setTextColor(ink)
        view.background = GradientDrawable().apply {
            setColor(soft); cornerRadius = 16 * view.resources.displayMetrics.density
        }
    }
}
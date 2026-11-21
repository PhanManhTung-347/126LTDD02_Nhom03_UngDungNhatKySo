package com.example.nhom03_nhatkyso.feature.user.activity

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.databinding.ViewActivitySummaryBinding
import com.example.nhom03_nhatkyso.domain.model.ActivityCategory
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.example.nhom03_nhatkyso.domain.model.CategoryRules
import com.example.nhom03_nhatkyso.feature.user.category.CategoryPalette

internal fun ActivityEntry.displayCategory(categories: List<ActivityCategory>): ActivityCategory? =
    categories.firstOrNull { it.id == categoryId }
        ?: categories.firstOrNull { CategoryRules.key(it.name) == CategoryRules.key(category) }

internal fun Fragment.openActivityDetails(id: String) {
    rootNav().navigate(R.id.activityDetailFragment, Bundle().apply { putString("activityId", id) })
}

internal fun LinearLayout.addActivitySummary(
    inflater: LayoutInflater,
    entry: ActivityEntry,
    subtitle: String,
    category: ActivityCategory?,
    selected: Boolean = false,
    onDetail: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val row = ViewActivitySummaryBinding.inflate(inflater, this, false)
    row.bindActivitySummary(entry, subtitle, category, selected, onDetail, onClick)
    addView(row.root, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(10) })
}

internal fun ViewActivitySummaryBinding.bindActivitySummary(
    entry: ActivityEntry,
    subtitle: String,
    category: ActivityCategory?,
    selected: Boolean = false,
    onDetail: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val row = this
    val context = root.context
    val (ink, surface) = CategoryPalette.colors(context, category?.colorKey ?: "slate")
    row.root.setCardBackgroundColor(surface)
    row.root.setStrokeColor(ColorStateList.valueOf(if (selected) ink else ContextCompat.getColor(context, R.color.nks_line)))
    row.root.isSelected = selected
    row.activityTitle.text = entry.title
    row.activitySubtitle.text = subtitle
    row.categoryIcon.text = CategoryPalette.emoji(category?.iconKey ?: "other")
    row.categoryIcon.setTextColor(ink)
    row.categoryIcon.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
    row.rowChevron.isVisible = onDetail == null
    row.rowDetail.isVisible = onDetail != null
    row.rowDetail.setOnClickListener { onDetail?.invoke() }
    row.root.setOnClickListener { onClick() }
}

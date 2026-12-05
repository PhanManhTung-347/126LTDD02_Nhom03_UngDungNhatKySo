package com.example.nhom03_nhatkyso.feature.user.category

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.nhom03_nhatkyso.databinding.ViewActivityCategoryBinding

class ActivityCategoryAdapter(private val open: (String) -> Unit) :
    ListAdapter<ActivityCategoryRow, ActivityCategoryAdapter.Holder>(Diff) {
    class Holder(val ui: ViewActivityCategoryBinding) : RecyclerView.ViewHolder(ui.root)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ViewActivityCategoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        val c = row.category
        val ui = holder.ui
        CategoryPalette.badge(ui.tvIcon, c)
        ui.tvName.text = c.name
        ui.tvDescription.text = c.description.ifBlank { "Danh mục của bạn" }
        val minutes = row.durationMillis / 60_000L
        ui.tvUsage.text = "${row.finishedCount} hoạt động đã lưu · $minutes phút" +
                if (row.hasRunning) " · đang sử dụng" else if (c.isOther) " · danh mục mặc định" else ""
        ui.tvUsage.setTextColor(CategoryPalette.colors(ui.root.context, c.colorKey).first)
        ui.root.setOnClickListener { open(c.id) }
    }
    private object Diff : DiffUtil.ItemCallback<ActivityCategoryRow>() {
        override fun areItemsTheSame(oldItem: ActivityCategoryRow, newItem: ActivityCategoryRow) = oldItem.category.id == newItem.category.id
        override fun areContentsTheSame(oldItem: ActivityCategoryRow, newItem: ActivityCategoryRow) = oldItem == newItem
    }
}
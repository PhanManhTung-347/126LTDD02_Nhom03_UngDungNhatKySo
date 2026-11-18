package com.example.nhom03_nhatkyso.feature.user.activity

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.ViewActivitySummaryBinding
import com.example.nhom03_nhatkyso.domain.model.ActivityCategory
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry

internal data class ActivitySummaryItem(val entry: ActivityEntry, val category: ActivityCategory?)

internal class ActivitySummaryAdapter(private val onOpen: (String) -> Unit) :
    ListAdapter<ActivitySummaryItem, ActivitySummaryAdapter.Holder>(Diff) {

    class Holder(val binding: ViewActivitySummaryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ViewActivitySummaryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        (binding.root.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin = parent.context.dp(10)
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val (entry, category) = getItem(position)
        val time = DateUtils.format(entry.startedAt, "dd/MM/yyyy · HH:mm")
        val meta = listOfNotNull(time, category?.name ?: entry.category, "${entry.durationMillis / 60_000} phút",
            "GPS".takeIf { entry.gpsEnabled }).joinToString(" · ")
        holder.binding.bindActivitySummary(entry, meta, category) { onOpen(entry.id) }
    }

    private object Diff : DiffUtil.ItemCallback<ActivitySummaryItem>() {
        override fun areItemsTheSame(old: ActivitySummaryItem, new: ActivitySummaryItem) = old.entry.id == new.entry.id
        override fun areContentsTheSame(old: ActivitySummaryItem, new: ActivitySummaryItem) = old == new
    }
}

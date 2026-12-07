package com.example.nhom03_nhatkyso.feature.user.diary.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.databinding.ItemDiaryEntryBinding
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry

internal class DiaryEntryAdapter(private val open: (String) -> Unit) :
    ListAdapter<DiaryEntry, DiaryEntryAdapter.Holder>(Diff) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemDiaryEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemDiaryEntryBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(entry: DiaryEntry) {
            binding.entry.tvTitle.text = entry.title
            binding.entry.tvSubtitle.text = listOfNotNull(
                entry.mood, entry.photoUris.takeIf { it.isNotEmpty() }?.let { "${it.size} ảnh" }
            ).joinToString(" · ")
            binding.entry.root.setBackgroundResource(R.drawable.bg_nks_card_line)
            binding.entry.root.setOnClickListener { open(entry.id) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<DiaryEntry>() {
        override fun areItemsTheSame(old: DiaryEntry, new: DiaryEntry): Boolean = old.id == new.id
        override fun areContentsTheSame(old: DiaryEntry, new: DiaryEntry): Boolean = old == new
    }
}

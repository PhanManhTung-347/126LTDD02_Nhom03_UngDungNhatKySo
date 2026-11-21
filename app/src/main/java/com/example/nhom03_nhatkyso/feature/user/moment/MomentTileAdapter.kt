package com.example.nhom03_nhatkyso.feature.user.moment

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.nhom03_nhatkyso.core.ui.MoodPalette
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.core.validation.ImageValidation
import com.example.nhom03_nhatkyso.databinding.ViewMomentTileBinding
import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import kotlinx.coroutines.Job

internal class MomentTileAdapter(
    private val owner: LifecycleOwner,
    private val onOpen: (String) -> Unit
) : ListAdapter<MomentEntry, MomentTileAdapter.Holder>(Diff) {
    class Holder(val binding: ViewMomentTileBinding) : RecyclerView.ViewHolder(binding.root) {
        var preview: Job? = null
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ViewMomentTileBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val moment = getItem(position)
        val ui = holder.binding
        val context = ui.root.context
        holder.preview?.cancel()
        holder.preview = ImageValidation.preview(owner, ui.momentPhoto, moment.photoUri)
        ui.momentTitle.text = moment.title
        ui.momentTime.text = DateUtils.format(moment.createdAt, "dd/MM/yyyy · HH:mm")
        ui.momentMood.text = moment.mood
        ui.momentMood.setTextColor(ContextCompat.getColor(context, MoodPalette.color(moment.mood)))
        ui.momentInfo.setBackgroundColor(ContextCompat.getColor(context, MoodPalette.surface(moment.mood)))
        ui.favoriteTag.isVisible = moment.isFavorite
        ui.root.setOnClickListener { onOpen(moment.id) }
    }

    override fun onViewRecycled(holder: Holder) {
        holder.preview?.cancel()
        holder.preview = null
        holder.binding.momentPhoto.tag = null
        holder.binding.momentPhoto.setImageDrawable(null)
        super.onViewRecycled(holder)
    }

    private object Diff : DiffUtil.ItemCallback<MomentEntry>() {
        override fun areItemsTheSame(old: MomentEntry, new: MomentEntry) = old.id == new.id
        override fun areContentsTheSame(old: MomentEntry, new: MomentEntry) = old == new
    }
}

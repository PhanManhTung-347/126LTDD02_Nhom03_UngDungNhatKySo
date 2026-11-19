package com.example.nhom03_nhatkyso.feature.user.moment

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import com.example.nhom03_nhatkyso.domain.repository.MomentRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

internal data class MomentListState(val favoritesOnly: Boolean = false, val moments: List<MomentEntry> = emptyList())

internal class MomentListViewModel(
    private val saved: SavedStateHandle,
    userId: String,
    day: Long?,
    repository: MomentRepository
) : ViewModel() {
    val state = combine(repository.entries, saved.getStateFlow("favoritesOnly", false)) { all, favoritesOnly ->
        val moments = all.filter {
            it.userId == userId && !it.isDeleted && (!favoritesOnly || it.isFavorite) &&
                (day == null || DateUtils.sameDay(it.createdAt, day))
        }
        MomentListState(favoritesOnly, moments)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MomentListState())

    fun showFavorites(value: Boolean) { saved["favoritesOnly"] = value }
}

package com.example.nhom03_nhatkyso.feature.user.activity

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.example.nhom03_nhatkyso.domain.model.CategoryRules
import com.example.nhom03_nhatkyso.domain.repository.ActivityCategoryRepository
import com.example.nhom03_nhatkyso.domain.repository.ActivityRepository
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

internal data class ActivityFilter(val id: String, val name: String, val color: String)
internal data class ActivityListState(
    val count: Int = 0,
    val selected: String = "all",
    val filters: List<ActivityFilter> = emptyList(),
    val rows: List<ActivitySummaryItem> = emptyList()
)

internal class ActivityListViewModel(
    private val saved: SavedStateHandle,
    userId: String,
    activities: ActivityRepository,
    categories: ActivityCategoryRepository
) : ViewModel() {
    val state = combine(activities.entries, categories.categories, saved.getStateFlow("filter", "all")) {
            allEntries, allCategories, selection ->
        val entries = allEntries.filter { it.userId == userId && !it.isDeleted && it.endedAt != null }
            .sortedByDescending { it.startedAt }
        val catalog = allCategories.filter { it.userId == userId }.ifEmpty { CategoryRules.defaults(userId) }
        val userFilters = (catalog.map { ActivityFilter(CategoryRules.key(it.name), it.name, it.colorKey) } +
            entries.map { ActivityFilter(CategoryRules.key(it.category), it.category, "slate") })
            .filter { it.id.isNotBlank() && it.id != CategoryRules.key("Chạy bộ") }.distinctBy { it.id }
        val filters = listOf(ActivityFilter("all", "", "teal"), ActivityFilter("running", "", "teal")) +
            userFilters.map { it.copy(id = "category:${it.id}") }
        val current = selection.takeIf { key -> filters.any { it.id == key } } ?: "all"
        val rows = entries.mapNotNull { entry ->
            val category = entry.displayCategory(catalog)
            val include = when (current) {
                "all" -> true
                "running" -> running(entry)
                else -> current == "category:${CategoryRules.key(category?.name ?: entry.category)}"
            }
            if (include) ActivitySummaryItem(entry, category) else null
        }
        ActivityListState(entries.size, current, filters, rows)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ActivityListState())

    fun select(filterId: String) { saved["filter"] = filterId }

    private fun running(entry: ActivityEntry): Boolean {
        val title = Normalizer.normalize("${entry.title} ${entry.category}", Normalizer.Form.NFD)
            .replace(MARKS, "").lowercase(Locale.ROOT)
        return RUNNING.containsMatchIn(title)
    }

    private companion object {
        val MARKS = Regex("\\p{M}+")
        val RUNNING = Regex("(^|\\W)(chay bo|chay|running|jogging)(\\W|$)")
    }
}

package com.example.nhom03_nhatkyso.feature.user.category

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.domain.model.ActivityCategory
import com.example.nhom03_nhatkyso.domain.repository.ActivityCategoryRepository
import com.example.nhom03_nhatkyso.domain.repository.ActivityRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

data class ActivityCategoryRow(val category: ActivityCategory, val finishedCount: Int,
                               val durationMillis: Long, val hasRunning: Boolean)

class ActivityCategoryViewModel(
    private val userId: String,
    private val repository: ActivityCategoryRepository,
    activityRepository: ActivityRepository
) : ViewModel() {
    val rows: LiveData<List<ActivityCategoryRow>> = combine(repository.categories, activityRepository.entries) { categories, activities ->
        val grouped = activities.filter { it.userId == userId && !it.isDeleted }.groupBy { it.categoryId }
        categories.filter { it.userId == userId }.map { c ->
            val linked = grouped[c.id].orEmpty()
            val done = linked.filter { it.endedAt != null }
            ActivityCategoryRow(c, done.size, done.sumOf { it.durationMillis.coerceAtLeast(0L) },
                linked.any { it.endedAt == null })
        }
    }.flowOn(Dispatchers.Default).asLiveData()
    private val mutableBusy = MutableLiveData(false)
    val busy: LiveData<Boolean> = mutableBusy
    private val mutableReady = MutableLiveData(false)
    val ready: LiveData<Boolean> = mutableReady
    private val mutableError = MutableLiveData<String?>(null)
    val error: LiveData<String?> = mutableError
    private val mutableDone = MutableLiveData<String?>(null)
    val done: LiveData<String?> = mutableDone
    val storageError: String? get() = repository.readError

    init { run {
        repository.ensureCategories(userId)
        mutableReady.value = true
    } }

    fun save(id: String?, name: String, description: String, icon: String, color: String) = run {
        repository.saveCategory(userId, id, name, description, icon, color)
        mutableDone.value = if (id == null) "Đã thêm danh mục mới" else "Đã cập nhật danh mục"
    }
    fun delete(id: String) = run {
        repository.deleteCategory(userId, id)
        mutableDone.value = "Đã xóa danh mục và chuyển hoạt động về Khác"
    }
    fun find(id: String): ActivityCategory? = repository.categories.value.firstOrNull { it.userId == userId && it.id == id }
    fun clearError() { mutableError.value = null }
    fun consumeDone() { mutableDone.value = null }

    private fun run(action: suspend () -> Unit) {
        if (mutableBusy.value == true) return
        mutableBusy.value = true
        mutableError.value = null
        viewModelScope.launch {
            try { action() }
            catch (error: CancellationException) { throw error }
            catch (error: Exception) { mutableError.value = error.message ?: "Chưa lưu được thay đổi." }
            finally { mutableBusy.value = false }
        }
    }
}
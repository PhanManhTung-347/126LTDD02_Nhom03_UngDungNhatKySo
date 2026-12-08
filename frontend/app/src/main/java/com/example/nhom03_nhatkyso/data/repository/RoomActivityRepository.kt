package com.example.nhom03_nhatkyso.data.repository

import com.example.nhom03_nhatkyso.data.local.room.RoomPersonalStore
import com.example.nhom03_nhatkyso.data.local.room.entity.*
import androidx.room.withTransaction
import com.example.nhom03_nhatkyso.data.repository.sync.PersonalSyncRows
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.data.local.backup.ActivityStore
import com.example.nhom03_nhatkyso.domain.model.ActivityCategory
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.example.nhom03_nhatkyso.domain.model.CategoryRules
import com.example.nhom03_nhatkyso.domain.repository.ActivityCategoryRepository
import com.example.nhom03_nhatkyso.domain.repository.ActivityRepository
import java.util.UUID
import kotlinx.coroutines.flow.asStateFlow

internal class RoomActivityRepository(
    private val storage: RoomPersonalStore,
    private val canSync: (String) -> Boolean = { false }
) :
    ActivityRepository, ActivityCategoryRepository {
    override val entries = storage.activities.asStateFlow()
    override val categories = storage.categories.asStateFlow()
    override val readError: String? get() = storage.readError
    private val current get() = ActivityStore(entries.value, categories.value)

    private fun withUser(store: ActivityStore, userId: String): ActivityStore {
        require(userId.isNotBlank()) { "Chưa xác định tài khoản." }
        return if (store.categories.any { it.userId == userId }) store
        else store.copy(categories = store.categories + CategoryRules.defaults(userId))
    }

    override suspend fun ensureCategories(userId: String) = storage.write {
        val next = withUser(current, userId)
        if (next != current) commit(next)
    }

    override suspend fun saveActivity(entry: ActivityEntry) = storage.write {
        require(entry.id.isNotBlank() && entry.userId.isNotBlank()) { "Thiếu mã hoạt động hoặc tài khoản." }
        if (!entry.isDeleted) NksValidation.requireValid(NksValidation.title(entry.title), NksValidation.note(entry.note), NksValidation.day(entry.startedAt))
        require(entry.durationMillis >= 0L && entry.elapsedBeforePauseMillis >= 0L) { "Thời lượng không được âm." }
        require(entry.endedAt == null || entry.endedAt >= entry.startedAt) { "Giờ kết thúc phải sau giờ bắt đầu." }
        require(entry.isDeleted || entry.endedAt != null || current.activities.none {
            it.id != entry.id && it.userId == entry.userId && !it.isDeleted && it.endedAt == null
        }) { "Tài khoản đã có hoạt động chưa kết thúc." }
        val store = withUser(current, entry.userId)
        val old = store.activities.firstOrNull { it.id == entry.id }
        require(old == null || old.userId == entry.userId) { "Không thể sửa hoạt động của tài khoản khác." }
        require(entry.diaryId == null || entry.diaryId == old?.diaryId ||
            storage.diaries.value.any { it.id == entry.diaryId && it.userId == entry.userId }) {
            "Nhật ký liên kết không thuộc tài khoản này."
        }
        require(old?.endedAt == null || entry.endedAt != null) { "Hoạt động đã kết thúc, không thể khởi động lại bằng dữ liệu cũ." }
        val owned = store.categories.filter { it.userId == entry.userId }
        val category = if (entry.categoryId != null) owned.firstOrNull { it.id == entry.categoryId }
        else owned.firstOrNull { CategoryRules.key(it.name) == CategoryRules.key(entry.category) }
        require(category != null) { "Danh mục không còn tồn tại. Hãy chọn lại danh mục hoạt động." }
        val updated = entry.copy(categoryId = category.id, category = category.name)
        commit(store.copy(activities = (store.activities.filterNot { it.id == entry.id } + updated)
            .sortedByDescending { it.startedAt }))
    }

    override suspend fun saveCategory(userId: String, id: String?, name: String, description: String,
                                      iconKey: String, colorKey: String) = storage.write {
        val store = withUser(current, userId)
        val owned = store.categories.filter { it.userId == userId }
        val old = id?.let { target -> owned.firstOrNull { it.id == target }
            ?: error("Danh mục không còn tồn tại hoặc không thuộc tài khoản này.") }
        NksValidation.requireValid(NksValidation.categoryName(name),
            NksValidation.text(description, "Mô tả", CategoryRules.MAX_DESCRIPTION))
        val cleanName = CategoryRules.clean(name)
        val cleanDescription = description.trim()
        require(iconKey in CategoryRules.iconKeys && colorKey in CategoryRules.colorKeys) { "Biểu tượng hoặc màu không hợp lệ." }
        require(owned.none { it.id != id && CategoryRules.key(it.name) == CategoryRules.key(cleanName) }) { "Tên danh mục đã tồn tại." }
        require(old != null || owned.size < CategoryRules.MAX_CATEGORIES) { "Tối đa 50 danh mục cho mỗi tài khoản." }
        require(old?.isOther != true || cleanName == "Khác") { "Giữ tên Khác để tiếp nhận hoạt động khi xóa danh mục." }
        if (old != null && old.name != cleanName) requireNoRunning(store, old)
        val category = ActivityCategory(old?.id ?: UUID.randomUUID().toString(), userId,
            cleanName, cleanDescription, iconKey, colorKey, old?.systemKey)
        val nextCategories = if (old == null) store.categories + category
        else store.categories.map { if (it.id == old.id) category else it }
        val nextActivities = store.activities.map {
            if (it.userId == userId && it.categoryId == category.id) it.copy(category = category.name) else it
        }
        commit(ActivityStore(nextActivities, nextCategories))
    }

    override suspend fun deleteCategory(userId: String, id: String) = storage.write {
        val category = current.categories.firstOrNull { it.id == id && it.userId == userId }
            ?: error("Không tìm thấy danh mục của tài khoản này.")
        require(!category.isOther) { "Không thể xóa danh mục Khác." }
        requireNoRunning(current, category)
        val other = current.categories.first { it.userId == userId && it.isOther }
        val moved = current.activities.map {
            if (it.userId == userId && it.categoryId == id) it.copy(categoryId = other.id, category = other.name) else it
        }
        // Cùng một lần ghi: không có trạng thái xóa danh mục nhưng chưa chuyển hoạt động.
        commit(ActivityStore(moved, current.categories.filterNot { it.id == id && it.userId == userId }))
    }

    private fun requireNoRunning(store: ActivityStore, category: ActivityCategory) {
        require(store.activities.none { it.userId == category.userId && it.categoryId == category.id &&
                !it.isDeleted && it.endedAt == null }) {
            "Danh mục đang được dùng bởi hoạt động chưa kết thúc. Hãy lưu hoặc hủy hoạt động trước khi đổi tên/xóa danh mục."
        }
    }

    private suspend fun commit(next: ActivityStore) {
        val existing = current
        val oldCategories = existing.categories.associateBy { it.id }
        val previousActivities = existing.activities.associateBy { it.id }
        val changed = next.activities.filter { previousActivities[it.id] != it }
        val categoriesChanged = next.categories.filter { oldCategories[it.id] != it }
        val remaining = next.categories.map { it.id }.toSet()
        storage.db.withTransaction {
            if (categoriesChanged.isNotEmpty()) storage.db.categories().upsertAll(categoriesChanged.map(::CategoryEntity))
            if (changed.isNotEmpty()) storage.db.activities().upsertAll(changed.map(::ActivityEntity))
            val rows = PersonalSyncRows(storage)
            categoriesChanged.filter { canSync(it.userId) }.forEach { rows.queue(it) }
            changed.filter { canSync(it.userId) }.forEach { entry ->
                rows.queue(entry)
                if (entry.endedAt != null && !entry.isDeleted) {
                    storage.points.value.filter { it.userId == entry.userId && it.activityId == entry.id }
                        .forEach { rows.queue(it) }
                }
            }
            existing.categories.filterNot { it.id in remaining }.forEach {
                storage.db.categories().delete(it.id, it.userId)
                if (canSync(it.userId)) rows.queue(it, deleted = true)
            }
        }
        storage.activities.value = next.activities
        storage.categories.value = next.categories
    }
}

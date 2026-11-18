package com.example.nhom03_nhatkyso.data.local.room

import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.example.nhom03_nhatkyso.domain.model.SharedKind
import com.example.nhom03_nhatkyso.domain.model.SharedRef
import com.example.nhom03_nhatkyso.domain.repository.DiaryRepository
import java.util.UUID
import kotlinx.coroutines.flow.asStateFlow

internal class RoomDiaryRepository(
    private val store: RoomPersonalStore,
    private val hideFromSharing: suspend (SharedRef, String, suspend () -> Unit) -> Unit
) : DiaryRepository {
    override val entries = store.diaries.asStateFlow()

    override suspend fun saveDiary(entry: DiaryEntry) = store.write {
        require(entry.id.isNotBlank() && entry.userId.isNotBlank()) { "Thiếu mã nhật ký hoặc tài khoản." }
        val old = entries.value.firstOrNull { it.id == entry.id }
        require(old == null || old.userId == entry.userId) { "Bạn không thể sửa nhật ký của tài khoản khác." }
        require(old == null || old.createdAt == entry.createdAt) { "Không đổi ngày của nhật ký đã lưu." }
        if (!entry.isDeleted) {
            NksValidation.requireValid(NksValidation.title(entry.title), NksValidation.content(entry.content),
                NksValidation.mood(entry.mood), NksValidation.day(entry.createdAt), NksValidation.photos(entry.photoUris))
            require(findDaily(entry.userId, entry.createdAt, excluding = entry.id) == null) {
                "Ngày này đã có nhật ký. Hãy mở bản ghi hiện có để sửa."
            }
        }
        if (entry.isDeleted || entry.isDraft) {
            hideFromSharing(SharedRef(SharedKind.DIARY, entry.id), entry.userId) { put(entry) }
        } else put(entry)
    }

    override suspend fun deleteDiary(id: String, userId: String) = store.write {
        val entry = entries.value.firstOrNull { it.id == id && it.userId == userId }
            ?: error("Không tìm thấy nhật ký.")
        hideFromSharing(SharedRef(SharedKind.DIARY, id), userId) {
            put(entry.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
        }
    }

    override suspend fun getOrCreateDailyDiaryAtomic(userId: String, timestamp: Long): DiaryEntry = store.write {
        require(userId.isNotBlank()) { "Chưa xác định tài khoản." }
        NksValidation.requireValid(NksValidation.day(timestamp))
        findDaily(userId, timestamp) ?: DiaryEntry(UUID.randomUUID().toString(), userId,
            "Nhật ký ngày ${DateUtils.format(timestamp, "dd/MM/yyyy")}", "", null,
            timestamp, System.currentTimeMillis()).also { put(it) }
    }

    private fun findDaily(owner: String, timestamp: Long, excluding: String? = null) =
        entries.value.firstOrNull {
            it.id != excluding && it.userId == owner && !it.isDeleted && DateUtils.sameDay(it.createdAt, timestamp)
        }

    private suspend fun put(entry: DiaryEntry) {
        store.db.diaries().upsert(DiaryEntity(entry))
        store.diaries.value = (store.diaries.value.filterNot { it.id == entry.id } + entry)
            .sortedByDescending { it.updatedAt }
    }
}

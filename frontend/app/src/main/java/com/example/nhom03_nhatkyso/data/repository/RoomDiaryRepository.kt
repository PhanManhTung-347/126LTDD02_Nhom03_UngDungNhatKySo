package com.example.nhom03_nhatkyso.data.repository

import com.example.nhom03_nhatkyso.data.local.room.RoomPersonalStore
import com.example.nhom03_nhatkyso.data.local.room.entity.*
import androidx.room.withTransaction
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.example.nhom03_nhatkyso.domain.model.SharedKind
import com.example.nhom03_nhatkyso.domain.model.SharedRef
import com.example.nhom03_nhatkyso.domain.repository.DiaryRepository
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.asStateFlow
import com.example.nhom03_nhatkyso.data.remote.json
import com.example.nhom03_nhatkyso.data.repository.sync.PersonalOutbox

internal class RoomDiaryRepository(
    private val store: RoomPersonalStore,
    private val canSyncOwner: (String) -> Boolean = { false },
    private val hideFromSharing: suspend (SharedRef, String, suspend () -> Unit) -> Unit
) : DiaryRepository {

    override val entries = store.diaries.asStateFlow()

    override suspend fun saveDiary(entry: DiaryEntry) = store.write {
        require(entry.id.isNotBlank() && entry.userId.isNotBlank()) {
            "Thiếu mã nhật ký hoặc tài khoản."
        }

        val old = entries.value.firstOrNull { it.id == entry.id }
        require(old == null || old.userId == entry.userId) {
            "Bạn không thể sửa nhật ký của tài khoản khác."
        }
        require(old == null || old.createdAt == entry.createdAt) {
            "Không đổi ngày của nhật ký đã lưu."
        }

        if (!entry.isDeleted) {
            NksValidation.requireValid(
                NksValidation.title(entry.title),
                NksValidation.content(entry.content),
                NksValidation.mood(entry.mood),
                NksValidation.day(entry.createdAt),
                NksValidation.photos(entry.photoUris)
            )

            require(findDaily(entry.userId, entry.createdAt, excluding = entry.id) == null) {
                "Ngày này đã có nhật ký. Hãy mở bản ghi hiện có để sửa."
            }
        }

        if (entry.isDeleted || entry.isDraft) {
            hideFromSharing(SharedRef(SharedKind.DIARY, entry.id), entry.userId) {
                put(entry)
            }
        } else {
            put(entry)
        }
    }

    override suspend fun deleteDiary(id: String, userId: String) = store.write {
        val entry = entries.value.firstOrNull { it.id == id && it.userId == userId }
            ?: error("Không tìm thấy nhật ký.")

        if (entry.isDeleted) return@write

        hideFromSharing(SharedRef(SharedKind.DIARY, id), userId) {
            put(entry.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
        }
    }

    override suspend fun getOrCreateDailyDiaryAtomic(
        userId: String,
        timestamp: Long
    ): DiaryEntry = store.write {
        require(userId.isNotBlank()) { "Chưa xác định tài khoản." }
        NksValidation.requireValid(NksValidation.day(timestamp))

        findDaily(userId, timestamp) ?: DiaryEntry(
            id = UUID.randomUUID().toString(),
            userId = userId,
            title = "Nhật ký ngày ${DateUtils.format(timestamp, "dd/MM/yyyy")}",
            content = "",
            mood = null,
            createdAt = timestamp,
            updatedAt = System.currentTimeMillis()
        ).also { put(it) }
    }

    private fun findDaily(
        owner: String,
        timestamp: Long,
        excluding: String? = null
    ): DiaryEntry? = entries.value.firstOrNull {
        it.id != excluding &&
                it.userId == owner &&
                !it.isDeleted &&
                DateUtils.sameDay(it.createdAt, timestamp)
    }

    private suspend fun put(entry: DiaryEntry) {
        store.db.withTransaction {
            store.db.diaries().upsert(DiaryEntity(entry))

            if (canSyncOwner(entry.userId)) {
                enqueueDiary(entry)
            }
        }

        // Cập nhật giao diện sau khi giao dịch Room đã ghi thành công.
        store.diaries.value = (store.diaries.value.filterNot { it.id == entry.id } + entry)
            .sortedByDescending { it.updatedAt }
    }

    private suspend fun enqueueDiary(entry: DiaryEntry) {
        PersonalOutbox(store).enqueue(
            entry.userId, KIND, entry.id, entry.isDeleted,
            json("title" to entry.title, "content" to entry.content, "mood" to entry.mood,
                "createdAt" to entry.createdAt, "isDraft" to entry.isDraft),
            entry.photoUris, SimpleDateFormat("yyyy-MM-dd", Locale.US).format(entry.createdAt)
        )
    }

    private companion object { const val KIND = "DIARY" }
}

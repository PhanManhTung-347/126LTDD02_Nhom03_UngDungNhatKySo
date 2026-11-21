package com.example.nhom03_nhatkyso.data.local.room

import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import com.example.nhom03_nhatkyso.domain.model.SharedKind
import com.example.nhom03_nhatkyso.domain.model.SharedRef
import com.example.nhom03_nhatkyso.domain.repository.MomentRepository
import kotlinx.coroutines.flow.asStateFlow

internal class RoomMomentRepository(
    private val store: RoomPersonalStore,
    private val hideFromSharing: suspend (SharedRef, String, suspend () -> Unit) -> Unit
) : MomentRepository {
    override val entries = store.moments.asStateFlow()

    override suspend fun save(moment: MomentEntry) = store.write {
        require(moment.id.isNotBlank() && moment.userId.isNotBlank() && moment.diaryId.isNotBlank()) {
            "Thiếu mã khoảnh khắc, tài khoản hoặc nhật ký."
        }
        val current = entries.value.firstOrNull { it.id == moment.id }
        require(current == null || current.userId == moment.userId) { "Không thể sửa khoảnh khắc của tài khoản khác." }

        if (!moment.isDeleted) {
            NksValidation.requireValid(NksValidation.title(moment.title), NksValidation.note(moment.note),
                NksValidation.place(moment.place), NksValidation.mood(moment.mood), NksValidation.photoUri(moment.photoUri),
                NksValidation.day(moment.createdAt), NksValidation.location(moment.latitude, moment.longitude, moment.accuracyMeters))
            val diary = store.diaries.value.firstOrNull { it.id == moment.diaryId }
            require(diary?.userId == moment.userId || (diary == null && current?.diaryId == moment.diaryId)) {
                "Nhật ký liên kết không thuộc tài khoản này."
            }
            moment.activityId?.let { id ->
                val activity = store.activities.value.firstOrNull { it.id == id }
                require(activity?.userId == moment.userId || (activity == null && current?.activityId == id)) {
                    "Hoạt động liên kết không thuộc tài khoản này."
                }
            }
        }

        if (moment.isDeleted) hideFromSharing(SharedRef(SharedKind.MOMENT, moment.id), moment.userId) { put(moment) }
        else put(moment)
    }

    private suspend fun put(moment: MomentEntry) {
        store.db.moments().upsert(MomentEntity(moment))
        store.moments.value = (store.moments.value.filterNot { it.id == moment.id } + moment)
            .sortedByDescending { it.createdAt }
    }
}

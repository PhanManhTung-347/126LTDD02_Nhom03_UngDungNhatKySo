package com.example.nhom03_nhatkyso.feature.user.diary.viewmodel

import com.example.nhom03_nhatkyso.core.validation.NksValidation

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.example.nhom03_nhatkyso.domain.repository.DiaryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

class DiaryViewModel(
    private val repository: DiaryRepository
) : ViewModel() {

    val entries = repository.entries.asLiveData()

    private val mutableError = MutableLiveData<String?>(null)
    val error: LiveData<String?> = mutableError

    private val mutableBusy = MutableLiveData(false)
    val busy: LiveData<Boolean> = mutableBusy

    private val mutableSaved = MutableLiveData(false)
    val saved: LiveData<Boolean> = mutableSaved
    var lastSavedEntry: DiaryEntry? = null
        private set

    private val mutableDeleted = MutableLiveData(false)
    val deleted: LiveData<Boolean> = mutableDeleted

    fun save(
        userId: String,
        title: String,
        content: String,
        mood: String?,
        photoUris: List<String>,
        day: Long,
        entryId: String? = null
    ) {
        if (mutableBusy.value == true) return

        val invalid = listOf(NksValidation.title(title), NksValidation.content(content),
            NksValidation.mood(mood), NksValidation.photos(photoUris), NksValidation.day(day)).firstOrNull { it != null }
        if (invalid != null) { mutableError.value = invalid; return }

        mutableError.value = null

        mutableBusy.value = true
        viewModelScope.launch {

            try {
                val allEntries = repository.entries.first()

                val existing = if (entryId != null) {
                    allEntries.firstOrNull { it.id == entryId && it.userId == userId && !it.isDeleted }
                        ?: error("Nhật ký không còn tồn tại. Hãy quay lại danh sách.")
                } else null
                require(existing == null || DateUtils.sameDay(existing.createdAt, day)) {
                    "Không đổi ngày của nhật ký đã lưu."
                }
                require(allEntries.none { it.id != existing?.id && it.userId == userId && !it.isDeleted &&
                        DateUtils.sameDay(it.createdAt, day) }) { "Ngày này đã có nhật ký. Hãy mở bản ghi hiện có để sửa." }

                val diary = DiaryEntry(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    userId = userId,
                    title = title.trim(),
                    content = content.trim(),
                    mood = mood?.trim()?.takeIf { it.isNotEmpty() },
                    createdAt = existing?.createdAt ?: day,
                    updatedAt = System.currentTimeMillis(),
                    photoUris = photoUris.toList(),
                    isDraft = false,
                    isDeleted = false
                )

                repository.saveDiary(diary)
                lastSavedEntry = diary
                mutableSaved.value = true
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                mutableError.value =
                    exception.message ?: "Không thể lưu nhật ký."
            } finally {
                mutableBusy.value = false
            }
        }
    }

    fun delete(entry: DiaryEntry, userId: String) {
        if (mutableBusy.value == true) return

        mutableError.value = null

        mutableBusy.value = true
        viewModelScope.launch {

            try {
                repository.deleteDiary(entry.id, userId)
                mutableDeleted.value = true
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                mutableError.value =
                    exception.message ?: "Không thể xóa nhật ký."
            } finally {
                mutableBusy.value = false
            }
        }
    }

    fun consumeSaved() {
        mutableSaved.value = false
    }

    fun consumeDeleted() {
        mutableDeleted.value = false
    }

    fun clearError() {
        mutableError.value = null
    }

    private companion object {
        const val MAX_PHOTOS = 10
    }
}
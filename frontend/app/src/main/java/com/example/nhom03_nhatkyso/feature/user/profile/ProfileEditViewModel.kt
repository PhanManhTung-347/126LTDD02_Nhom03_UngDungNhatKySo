package com.example.nhom03_nhatkyso.feature.user.profile

import com.example.nhom03_nhatkyso.core.validation.NksValidation

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.data.local.ProfilePhotoStore
import com.example.nhom03_nhatkyso.domain.model.UserProfile
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.example.nhom03_nhatkyso.domain.repository.UserProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class ProfileDraft(
    val fullName: String,
    val displayName: String,
    val bio: String,
    val avatarPath: String?
)

class ProfileEditViewModel(
    private val repository: UserProfileRepository,
    private val photos: ProfilePhotoStore,
    private val user: UserSession
) : ViewModel() {
    private val mutableDraft = MutableLiveData<ProfileDraft?>(null)
    val draft: LiveData<ProfileDraft?> = mutableDraft
    private val mutableBusy = MutableLiveData(false)
    val busy: LiveData<Boolean> = mutableBusy
    private val mutableErrors = MutableLiveData<Map<String, String>>(emptyMap())
    val errors: LiveData<Map<String, String>> = mutableErrors
    private val mutableError = MutableLiveData<String?>(null)
    val error: LiveData<String?> = mutableError
    private val mutableSaved = MutableLiveData(false)
    val saved: LiveData<Boolean> = mutableSaved
    private val mutableDiscarded = MutableLiveData(false)
    val discarded: LiveData<Boolean> = mutableDiscarded
    private var base: UserProfile? = null
    private var started = false
    private var queuedPhoto: Pair<String, Boolean>? = null

    val hasChanges: Boolean get() {
        val original = base ?: return false
        val current = mutableDraft.value ?: return false
        return current != ProfileDraft(original.fullName, original.displayName,
            original.bio, original.avatarPath)
    }

    fun load(restored: ProfileDraft?) {
        if (started) return
        started = true
        mutableBusy.value = true
        viewModelScope.launch {
            try {
                val profile = repository.getOrCreate(user)
                base = profile
                mutableDraft.value = restored ?: ProfileDraft(profile.fullName,
                    profile.displayName, profile.bio, profile.avatarPath)
            } catch (error: CancellationException) { throw error } catch (error: Exception) {
                started = false
                mutableError.value = error.message ?: "Không đọc được hồ sơ."
            } finally {
                mutableBusy.value = false
                queuedPhoto?.takeIf { base != null }?.let {
                    queuedPhoto = null
                    selectPhoto(it.first, it.second)
                }
            }
        }
    }

    fun changeName(value: String) = edit { it.copy(fullName = value) }
    fun changeDisplayName(value: String) = edit { it.copy(displayName = value) }
    fun changeBio(value: String) = edit { it.copy(bio = value) }
    private fun edit(transform: (ProfileDraft) -> ProfileDraft) {
        if (mutableBusy.value == true) return
        mutableDraft.value?.let { mutableDraft.value = transform(it) }
        mutableErrors.value = emptyMap()
    }

    fun selectPhoto(source: String, fromCamera: Boolean = false) {
        if (base == null) { queuedPhoto = source to fromCamera; return }
        if (mutableBusy.value == true) return
        val current = mutableDraft.value ?: return
        mutableBusy.value = true
        viewModelScope.launch {
            try {
                val path = photos.importPhoto(user.id, source)
                mutableDraft.value = current.copy(avatarPath = path)
                if (current.avatarPath != base?.avatarPath) photos.deleteDraft(current.avatarPath, user.id)
            } catch (error: CancellationException) { throw error } catch (error: Exception) { mutableError.value = error.message ?: "Không xử lý được ảnh." } finally {
                if (fromCamera) photos.deleteCameraSource(source)
                mutableBusy.value = false
            }
        }
    }

    fun removePhoto() {
        if (mutableBusy.value == true) return
        val current = mutableDraft.value ?: return
        mutableDraft.value = current.copy(avatarPath = null)
        if (current.avatarPath != base?.avatarPath) viewModelScope.launch {
            photos.deleteDraft(current.avatarPath, user.id)
        }
    }

    fun discard() {
        if (mutableBusy.value == true) return
        mutableBusy.value = true
        viewModelScope.launch {
            try {
                val path = mutableDraft.value?.avatarPath
                if (path != base?.avatarPath) photos.deleteDraft(path, user.id)
                mutableDiscarded.value = true
            } finally { mutableBusy.value = false }
        }
    }

    fun consumeDiscarded() { mutableDiscarded.value = false }

    fun save() {
        if (mutableBusy.value == true) return
        val original = base ?: return
        val value = mutableDraft.value ?: return
        val fields = NksValidation.profile(value.fullName, value.displayName, value.bio)
        mutableErrors.value = fields
        if (fields.isNotEmpty()) return
        mutableBusy.value = true
        viewModelScope.launch {
            try {
                base = repository.save(original.copy(fullName = value.fullName,
                    displayName = value.displayName, bio = value.bio, avatarPath = value.avatarPath))
                // Chỉ xóa ảnh cũ sau khi JSON mới đã ghi thành công.
                // The sync outbox can still need the prior avatar while a request is sending.
                if (user.isLocal && original.avatarPath != value.avatarPath) photos.deleteDraft(original.avatarPath, user.id)
                mutableSaved.value = true
            } catch (error: CancellationException) { throw error } catch (error: Exception) { mutableError.value = error.message ?: "Chưa lưu được hồ sơ." } finally { mutableBusy.value = false }
        }
    }

    fun clearError() { mutableError.value = null }
    fun consumeSaved() { mutableSaved.value = false }
}

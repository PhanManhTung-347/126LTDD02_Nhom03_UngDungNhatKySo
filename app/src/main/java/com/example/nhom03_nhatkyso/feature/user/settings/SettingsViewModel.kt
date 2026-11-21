package com.example.nhom03_nhatkyso.feature.user.settings

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.core.reminder.DiaryReminderScheduler
import com.example.nhom03_nhatkyso.data.local.LocalUserSettingsRepository
import com.example.nhom03_nhatkyso.domain.model.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val userId: String,
    private val repository: LocalUserSettingsRepository,
    private val scheduler: DiaryReminderScheduler
) : ViewModel() {
    private val mutableSettings = MutableLiveData(repository.get(userId))
    val settings: LiveData<UserSettings> = mutableSettings
    private val mutableBusy = MutableLiveData(false)
    val busy: LiveData<Boolean> = mutableBusy
    private val mutableError = MutableLiveData<String?>(null)
    val error: LiveData<String?> = mutableError
    private val mutableSaved = MutableLiveData(false)
    val saved: LiveData<Boolean> = mutableSaved

    fun refresh() { if (mutableBusy.value != true) mutableSettings.value = repository.get(userId) }
    fun saveGps(enabled: Boolean) = update(false) { it.copy(gpsDefault = enabled) }
    fun saveReminder(enabled: Boolean, hour: Int, minute: Int) = update(true) {
        it.copy(reminderEnabled = enabled, reminderHour = hour, reminderMinute = minute)
    }

    private fun update(reportSaved: Boolean, transform: (UserSettings) -> UserSettings) {
        if (mutableBusy.value == true) return
        mutableBusy.value = true
        mutableError.value = null
        viewModelScope.launch {
            try {
                mutableSettings.value = repository.update(userId, transform)
                scheduler.refresh()
                val scheduleError = repository.schedulerError()
                if (scheduleError != null) mutableError.value = "Đã lưu tùy chọn, nhưng chưa đặt được lịch: $scheduleError"
                else if (reportSaved) mutableSaved.value = true
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                mutableSettings.value = repository.get(userId)
                mutableError.value = error.message ?: "Không lưu được cài đặt."
            } finally { mutableBusy.value = false }
        }
    }
    fun consumeSaved() { mutableSaved.value = false }
    fun clearError() { mutableError.value = null }
}
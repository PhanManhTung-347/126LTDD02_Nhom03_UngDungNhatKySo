package com.example.nhom03_nhatkyso.feature.user.tracking

import android.os.SystemClock
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.example.nhom03_nhatkyso.domain.repository.ActivityRepository
import com.example.nhom03_nhatkyso.domain.repository.ActivityLocationRepository
import com.example.nhom03_nhatkyso.domain.repository.DiaryRepository
import com.example.nhom03_nhatkyso.domain.repository.getOrCreateDailyDiary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

class ActivityViewModel(
    private val activityRepository: ActivityRepository,
    private val diaryRepository: DiaryRepository,
    private val locationRepository: ActivityLocationRepository
) : ViewModel() {
    val entries = activityRepository.entries.asLiveData()
    private val active = MutableLiveData<ActivityEntry?>(null)
    val activeActivity: LiveData<ActivityEntry?> = active
    private val elapsed = MutableLiveData(0L)
    val elapsedMillis: LiveData<Long> = elapsed
    private val errorState = MutableLiveData<String?>(null)
    val error: LiveData<String?> = errorState
    private val busyState = MutableLiveData(false)
    val busy: LiveData<Boolean> = busyState
    private var completedActivity: ActivityEntry? = null

    fun consumeCompletedActivity(): ActivityEntry? = completedActivity.also { completedActivity = null }

    private var owner: String? = null
    private var timerJob: Job? = null

    fun bindUser(userId: String) {
        if (busyState.value == true || userId.isBlank()) return
        owner = userId
        active.value = activityRepository.entries.value.firstOrNull {
            it.userId == userId && !it.isDeleted && it.endedAt == null
        }
        restartTimer()
    }
    private fun current(): ActivityEntry {
        val shown = active.value ?: error("Không có hoạt động đang ghi.")
        return activityRepository.entries.value.firstOrNull {
            it.id == shown.id && it.userId == owner && !it.isDeleted && it.endedAt == null
        } ?: error("Hoạt động đã kết thúc hoặc không thuộc tài khoản hiện tại.")
    }
    private fun operation(block: suspend () -> Unit) {
        if (busyState.value == true) return
        busyState.value = true
        errorState.value = null
        viewModelScope.launch {
            try { block() } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) { errorState.value = error.message ?: "Không hoàn tất thao tác." } finally { busyState.value = false; restartTimer() }
        }
    }
    fun start(userId: String, title: String, category: String, note: String,
              gpsEnabled: Boolean = false, categoryId: String? = null) {
        if (busyState.value == true) return
        bindUser(userId)
        operation {
            require(userId.isNotBlank()) { "Chưa xác định tài khoản." }
            NksValidation.requireValid(NksValidation.title(title), NksValidation.note(note))
            require(!categoryId.isNullOrBlank()) { "Hãy chọn danh mục hoạt động." }
            require(active.value == null) { "Bạn đang có hoạt động chưa kết thúc. Hãy mở lại hoạt động đó." }
            val entry = ActivityEntry(UUID.randomUUID().toString(), userId, NksValidation.clean(title),
                category, NksValidation.clean(note), System.currentTimeMillis(),
                resumedAtElapsedRealtime = SystemClock.elapsedRealtime(), gpsEnabled = gpsEnabled,
                categoryId = categoryId)
            activityRepository.saveActivity(entry)
            active.value = entry
        }
    }
    fun pauseOrResume() = operation {
        val entry = current()
        val duration = calculateElapsed(entry)
        val updated = if (entry.isPaused) entry.copy(isPaused = false,
            resumedAtElapsedRealtime = SystemClock.elapsedRealtime())
        else entry.copy(isPaused = true, durationMillis = duration,
            elapsedBeforePauseMillis = duration, resumedAtElapsedRealtime = 0L)
        activityRepository.saveActivity(updated)
        active.value = updated
    }
    fun updateNote(note: String) = operation {
        NksValidation.requireValid(NksValidation.note(note))
        val updated = current().copy(note = NksValidation.clean(note))
        activityRepository.saveActivity(updated)
        active.value = updated
    }
    fun finish() = operation {
        val entry = current()
        val now = System.currentTimeMillis()
        require(now >= entry.startedAt) { "Giờ hệ thống đang trước thời điểm bắt đầu. Hãy kiểm tra lại giờ thiết bị." }
        val duration = calculateElapsed(entry)
        val diary = diaryRepository.getOrCreateDailyDiary(entry.userId, entry.startedAt)
        val completed = entry.copy(endedAt = now, durationMillis = duration,
            elapsedBeforePauseMillis = duration, resumedAtElapsedRealtime = 0L,
            isPaused = true, diaryId = diary.id)
        activityRepository.saveActivity(completed)
        completedActivity = completed
        elapsed.value = duration
        active.value = null
    }
    fun cancel() = operation {
        val entry = current()
        activityRepository.saveActivity(entry.copy(endedAt = maxOf(System.currentTimeMillis(), entry.startedAt),
            isDeleted = true, isPaused = true, resumedAtElapsedRealtime = 0L))
        active.value = null
        elapsed.value = 0L
        try { locationRepository.deletePoints(entry.id) } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { errorState.value = "Đã hủy hoạt động; chưa dọn được điểm GPS cũ. Điểm này không hiển thị trong hành trình." }
    }
    fun clearError() { errorState.value = null }
    private fun calculateElapsed(entry: ActivityEntry): Long {
        val base = entry.elapsedBeforePauseMillis.coerceAtLeast(0L)
        if (entry.isPaused || entry.resumedAtElapsedRealtime <= 0L) return base
        return base + (SystemClock.elapsedRealtime() - entry.resumedAtElapsedRealtime).coerceAtLeast(0L)
    }
    private fun restartTimer() {
        timerJob?.cancel()
        val entry = active.value ?: return
        elapsed.value = calculateElapsed(entry)
        if (entry.isPaused) return
        timerJob = viewModelScope.launch {
            while (true) {
                val latest = active.value ?: break
                elapsed.value = calculateElapsed(latest)
                if (latest.isPaused) break
                delay(1000L)
            }
        }
    }
    override fun onCleared() { timerJob?.cancel(); super.onCleared() }
}
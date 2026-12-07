package com.example.nhom03_nhatkyso.feature.user.diary.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.data.local.room.entity.SyncOutboxEntity
import com.example.nhom03_nhatkyso.data.repository.sync.DiaryPushResult
import com.example.nhom03_nhatkyso.data.repository.sync.DiarySyncRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class DiarySyncNotice(val title: String, val message: String)

internal class DiarySyncViewModel(private val repository: DiarySyncRepository) : ViewModel() {
    private val mutableBusy = MutableLiveData(false)
    val busy: LiveData<Boolean> = mutableBusy

    private val mutableNotice = MutableLiveData<DiarySyncNotice?>()
    val notice: LiveData<DiarySyncNotice?> = mutableNotice

    fun synchronize(ownerId: String) {
        if (mutableBusy.value == true) return
        mutableBusy.value = true
        viewModelScope.launch {
            var sent: DiaryPushResult? = null
            try {
                val pulled = repository.synchronize(ownerId) { sent = it }
                val pushed = requireNotNull(sent)
                val message = buildString {
                    appendLine("Đã gửi ${pushed.sent} thay đổi.")
                    append("Đã tải ${pulled.applied} thay đổi từ máy chủ.")
                    if (pushed.waiting > 0) append("\nCó ${pushed.waiting} bản ghi đang chờ gửi.")
                    if (pulled.waiting > 0) append("\nCó ${pulled.waiting} bản đang chờ áp dụng.")
                    pushed.firstProblem?.let { append("\n$it") }
                }
                mutableNotice.value = DiarySyncNotice("Đồng bộ dữ liệu", message)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message = buildString {
                    sent?.let { appendLine("Đã gửi ${it.sent} thay đổi trước khi tải về.") }
                    append(error.message ?: "Kiểm tra kết nối rồi thử lại.")
                }
                mutableNotice.value = DiarySyncNotice("Đồng bộ bị gián đoạn", message)
            } finally {
                mutableBusy.value = false
            }
        }
    }

    private val mutableBlocked = MutableLiveData<List<SyncOutboxEntity>?>()
    val blocked: LiveData<List<SyncOutboxEntity>?> = mutableBlocked

    fun enrollExisting(owner: String) = runQueueTask {
        val count = repository.enrollExisting(owner)
        mutableNotice.value = DiarySyncNotice("Dữ liệu có sẵn", "Đã đưa $count mục vào hàng đợi. Bấm Đồng bộ để gửi.")
    }

    fun loadBlocked(owner: String) = runQueueTask {
        mutableBlocked.value = repository.blocked(owner)
    }

    fun resolve(owner: String, entry: SyncOutboxEntity, choice: String) = runQueueTask {
        repository.resolve(owner, entry, choice)
        mutableNotice.value = DiarySyncNotice("Đã cập nhật hàng đợi", "Bấm Đồng bộ để áp dụng thay đổi.")
    }

    fun consumeBlocked() { mutableBlocked.value = null }

    private fun runQueueTask(task: suspend () -> Unit) {
        if (mutableBusy.value == true) return
        mutableBusy.value = true
        viewModelScope.launch {
            try {
                task()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                mutableNotice.value = DiarySyncNotice("Chưa xử lý được", failure.message.orEmpty())
            } finally {
                mutableBusy.value = false
            }
        }
    }

    fun consumeNotice() { mutableNotice.value = null }
}

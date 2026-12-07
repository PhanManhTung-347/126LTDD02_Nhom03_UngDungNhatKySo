package com.example.nhom03_nhatkyso.feature.user.settings

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.data.repository.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal sealed interface CloudEvent {
    data class Message(val text: String) : CloudEvent
    data class Backups(val data: CloudBackupList, val restorable: Boolean) : CloudEvent
    data class Devices(val data: List<CloudDevice>) : CloudEvent
    data class CleanupPreview(val data: CleanupResult) : CloudEvent
    data object PasswordChanged : CloudEvent
}

internal data class CloudToolsState(val busy: Boolean = false, val event: CloudEvent? = null)

internal class CloudToolsViewModel(private val repository: CloudToolsRepository, private val owner: String) : ViewModel() {
    private val mutable = MutableLiveData(CloudToolsState())
    val state: LiveData<CloudToolsState> = mutable

    fun create() = run { repository.create(owner); CloudEvent.Message("Đã tạo bản sao trên máy chủ.") }
    fun list(restore: Boolean) = run {
        CloudEvent.Backups(if (restore) repository.prepareRestore(owner) else repository.backups(owner), restore)
    }
    fun restore(id: String, version: Long) = run {
        val result = repository.restore(owner, id, version)
        val detail = when (result.waiting) {
            -1 -> "Chưa tải lại dữ liệu trên máy. Bấm Đồng bộ khi mạng ổn định."
            0 -> "Đã tải các thay đổi của máy chủ."
            else -> "Còn ${result.waiting} mục chưa áp dụng. Mở màn Nhật ký để đồng bộ tiếp."
        }
        CloudEvent.Message("Đã khôi phục ${result.restored} mục trên máy chủ. $detail")
    }
    fun devices() = run { CloudEvent.Devices(repository.devices(owner)) }
    fun revoke(id: String) = run {
        repository.revoke(owner, id)
        CloudEvent.Message("Đã thu hồi phiên. Nếu đây là phiên hiện tại, hãy đăng nhập lại.")
    }

    fun usage() = run {
        val result = repository.usage(owner)
        CloudEvent.Message("Đang sử dụng ${result.dataBytes} byte trên tổng ${result.quotaBytes} byte.")
    }

    fun cleanup(preview: Boolean) = run {
        val result = repository.cleanup(owner, preview)
        if (preview) CloudEvent.CleanupPreview(result)
        else CloudEvent.Message("Đã dọn ${result.count} ảnh (${result.bytes} byte)." +
            if (result.more) " Bấm xem trước để kiểm tra lô tiếp theo." else "")
    }

    fun password(current: String, next: String, repeated: String) = run {
        val problem = NksValidation.loginPassword(current) ?: NksValidation.newPassword(next)
            ?: NksValidation.confirmation(next, repeated)
        if (problem != null) CloudEvent.Message(problem)
        else {
            repository.changePassword(owner, current, next)
            CloudEvent.PasswordChanged
        }
    }

    fun consume() { if (mutable.value?.busy == false) mutable.value = CloudToolsState() }

    private fun run(task: suspend () -> CloudEvent) {
        if (mutable.value?.busy == true) return
        mutable.value = CloudToolsState(busy = true)
        viewModelScope.launch {
            try {
                mutable.value = CloudToolsState(event = task())
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                mutable.value = CloudToolsState(event = CloudEvent.Message(failure.message ?: "Chưa thực hiện được."))
            }
        }
    }
}

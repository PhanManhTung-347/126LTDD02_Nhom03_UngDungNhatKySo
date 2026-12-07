package com.example.nhom03_nhatkyso.feature.user.ai

import android.app.Application
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.NhatKySoApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class AiFlowViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    val input = AiInput.read(requireNotNull(saved.get<Bundle>("input")))
    private val container = (app as NhatKySoApplication).container
    private val repository: AiRepository get() = container.aiRepository
    private var job: Job? = null
    private var sequence = 0
    private var variation = saved.get<Int>("variation") ?: 0
    // Đồng ý chỉ cho dữ liệu của dialog hiện tại; không lưu vĩnh viễn vào tài khoản.
    var consented: Boolean
        get() = saved.get<Boolean>("ai17.consent") ?: false
        private set(value) { saved["ai17.consent"] = value }
    private val mutable = MutableLiveData(restore())
    val state: LiveData<AiState> = mutable

    fun consent(value: Boolean) { consented = value }
    private fun sameOwner() = input.owner == (container.session?.id ?: "local")

    private fun restore(): AiState {
        val stage = runCatching { AiStage.valueOf(saved.get<String>("stage") ?: "INTRO") }.getOrDefault(AiStage.INTRO)
        val task = runCatching { AiTask.valueOf(saved.get<String>("task") ?: "DRAFT") }.getOrDefault(AiTask.DRAFT)
        return AiState(
            stage = if (stage == AiStage.LOADING) AiStage.ERROR else stage,
            task = task,
            suggestion = saved.get<Bundle>("suggestion")?.let(AiSuggestion::read) ?: AiSuggestion(),
            selected = saved.get<Int>("selected") ?: 0,
            error = if (stage == AiStage.LOADING) "Phiên xử lý đã dừng. Nhấn Thử lại nếu bạn muốn gửi yêu cầu mới."
            else saved.get<String>("error").orEmpty()
        )
    }

    private fun emit(value: AiState) {
        saved["stage"] = value.stage.name; saved["task"] = value.task.name
        saved["suggestion"] = value.suggestion.bundle(); saved["selected"] = value.selected
        saved["error"] = value.error
        mutable.value = value
    }

    fun generate(task: AiTask) {
        if (mutable.value?.stage == AiStage.LOADING) return
        val error = when {
            !sameOwner() -> "Tài khoản đã thay đổi. Hãy đóng và mở lại tính năng AI."
            !consented && !AiUiConfig.previewEnabled -> "Hãy xác nhận đồng ý gửi dữ liệu trước khi dùng AI."
            else -> AiRequestRules.error(input, task)
        }
        if (error != null) { emit(AiState(AiStage.ERROR, task, error = error)); return }
        val token = ++sequence
        val attempt = variation++
        saved["variation"] = variation
        emit(AiState(AiStage.LOADING, task))
        job = viewModelScope.launch {
            try {
                val result = repository.generate(input, task, attempt)
                if (token == sequence && sameOwner()) emit(AiState(AiStage.RESULT, task, result))
                else if (token == sequence) emit(AiState(AiStage.ERROR, task, error = "Tài khoản đã thay đổi. Hãy mở lại màn hình."))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                if (token == sequence) emit(AiState(AiStage.ERROR, task,
                    error = (error as? AiUserException)?.message ?: "Chưa tạo được gợi ý. Hãy kiểm tra mạng và cấu hình AI."))
            }
        }
    }

    fun select(index: Int) {
        val value = mutable.value ?: return
        if (index in value.suggestion.options.indices) emit(value.copy(selected = index))
    }

    fun cancel() {
        sequence++; job?.cancel(); job = null
        if (mutable.value?.stage == AiStage.LOADING) emit(AiState())
    }
    override fun onCleared() { job?.cancel(); super.onCleared() }
}
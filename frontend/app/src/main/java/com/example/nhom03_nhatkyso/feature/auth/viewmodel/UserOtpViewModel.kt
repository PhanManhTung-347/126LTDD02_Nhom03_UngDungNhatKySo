package com.example.nhom03_nhatkyso.feature.auth.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.data.repository.RemoteAuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class UserOtpState(
    val busy: Boolean = false,
    val message: String = "",
    val completed: Boolean = false
)

internal class UserOtpViewModel(
    private val repository: RemoteAuthRepository
) : ViewModel() {
    private val mutableState = MutableLiveData(UserOtpState())
    val state: LiveData<UserOtpState> = mutableState

    fun resend(email: String, reset: Boolean) = perform("Nếu hợp lệ, yêu cầu gửi mã đã được tiếp nhận.") {
        if (reset) repository.requestPasswordReset(email) else repository.resendVerification(email)
    }

    fun confirm(email: String, reset: Boolean, code: String, password: String, repeat: String) {
        if (mutableState.value?.busy == true) return
        val problem = when {
            !code.matches(Regex("[0-9]{6}")) -> "Nhập đủ 6 chữ số."
            reset -> NksValidation.newPassword(password) ?: NksValidation.confirmation(password, repeat)
            else -> null
        }
        if (problem != null) {
            mutableState.value = UserOtpState(message = problem)
            return
        }
        perform("", completed = true) {
            if (reset) repository.resetPassword(email, code, password)
            else repository.verifyEmail(email, code)
        }
    }

    private fun perform(message: String, completed: Boolean = false, task: suspend () -> Unit) {
        if (mutableState.value?.busy == true) return
        mutableState.value = UserOtpState(busy = true)
        viewModelScope.launch {
            try {
                task()
                mutableState.value = UserOtpState(message = message, completed = completed)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                mutableState.value = UserOtpState(message = failure.message ?: "Hãy thử lại.")
            }
        }
    }

    fun consumeCompletion() {
        mutableState.value = UserOtpState()
    }
}

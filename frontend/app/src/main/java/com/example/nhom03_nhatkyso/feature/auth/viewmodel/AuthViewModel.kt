package com.example.nhom03_nhatkyso.feature.auth.viewmodel

import com.example.nhom03_nhatkyso.core.validation.NksValidation

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.domain.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

enum class AuthAction { REGISTER, RESET }
data class AuthUiState(
    val busy: Boolean = false,
    val errors: Map<String, String> = emptyMap(),
    val message: String? = null,
    val action: AuthAction? = null
)

class AuthViewModel(private val repository: AuthRepository) : ViewModel() {
    private val mutableState = MutableLiveData(AuthUiState())
    val state: LiveData<AuthUiState> = mutableState
    private fun reject(errors: Map<String, String>): Boolean {
        if (errors.isEmpty()) return false
        mutableState.value = AuthUiState(errors = errors, message = "Kiểm tra lại thông tin đã nhập.")
        return true
    }
    fun register(name: String, email: String, password: String, confirm: String, terms: Boolean) {
        if (state.value?.busy == true) return
        if (reject(NksValidation.errors("name" to NksValidation.displayName(name, required = true),
                "email" to NksValidation.email(email), "password" to NksValidation.newPassword(password),
                "confirm" to NksValidation.confirmation(password, confirm),
                "terms" to if (!terms) "Bạn cần đồng ý Điều khoản và Quyền riêng tư" else null))) return
        perform(AuthAction.REGISTER) { repository.register(name, email, password) }
    }
    fun forgot(email: String) {
        if (state.value?.busy == true) return
        if (reject(NksValidation.errors("email" to NksValidation.email(email)))) return
        perform(AuthAction.RESET) { repository.requestPasswordReset(email) }
    }
    private fun perform(action: AuthAction, task: suspend () -> Unit) {
        if (state.value?.busy == true) return
        mutableState.value = AuthUiState(busy = true)
        viewModelScope.launch {
            try {
                task()
                mutableState.value = AuthUiState(action = action)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutableState.value = AuthUiState(message = error.message ?: "Không thể xử lý yêu cầu.")
            }
        }
    }
    fun consumeAction() { mutableState.value = AuthUiState() }
}
package com.example.nhom03_nhatkyso.feature.auth.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.data.remote.ApiFailure
import com.example.nhom03_nhatkyso.domain.model.LoginDestination
import com.example.nhom03_nhatkyso.domain.repository.RoleLoginRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class RoleLoginState(
    val busy: Boolean = false,
    val emailError: String? = null,
    val passwordError: String? = null,
    val message: String? = null,
    val destination: LoginDestination? = null,
    val verifyEmail: String? = null
)
class RoleLoginViewModel(
    private val repository: RoleLoginRepository
) : ViewModel() {
    private val mutableState = MutableLiveData(RoleLoginState())
    val state: LiveData<RoleLoginState> = mutableState
    fun login(email: String, password: String) {
        if (state.value?.busy == true || state.value?.destination != null) return
        val emailError = NksValidation.email(email)
        val passwordError = NksValidation.loginPassword(password)
        if (emailError != null || passwordError != null) {
            mutableState.value = RoleLoginState(emailError = emailError, passwordError = passwordError)
            return
        }
        mutableState.value = RoleLoginState(busy = true)
        viewModelScope.launch {
            try {
                val result = repository.login(email, password)
                mutableState.value = RoleLoginState(destination = result)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                val requiresVerification = error is ApiFailure &&
                    error.status == 403 && error.problem().optString("title") == "verify_email"
                mutableState.value = RoleLoginState(
                    message = error.message ?: "Không thể đăng nhập.",
                    verifyEmail = email.trim().takeIf { requiresVerification }
                )
            }
        }
    }
    fun loginWithGoogle(idToken: String) {
        if (state.value?.busy == true || state.value?.destination != null) return

        mutableState.value = RoleLoginState(busy = true)
        viewModelScope.launch {
            try {
                val destination = repository.loginWithGoogle(idToken)
                mutableState.value = RoleLoginState(destination = destination)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                mutableState.value = RoleLoginState(
                    message = error.message ?: "Không thể đăng nhập bằng Google."
                )
            }
        }
    }
    fun consumeDestination() { mutableState.value = RoleLoginState() }
}

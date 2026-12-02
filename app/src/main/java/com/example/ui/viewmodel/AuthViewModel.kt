package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.PasswordStrengthEvaluation
import com.example.core.util.PasswordStrengthValidator
import com.example.di.QuoteProContainer
import com.example.domain.model.UserSession
import com.example.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * وضعیت رابط کاربری صفحه ورود و ثبت‌نام.
 */
data class AuthUiState(
    val isRegisterMode: Boolean = false,
    val fullName: String = "",
    val storeName: String = "",
    val guildName: String = "",
    val phoneOrEmail: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val passwordEvaluation: PasswordStrengthEvaluation = PasswordStrengthValidator.evaluate(""),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

/**
 * ViewModel صفحه ورود و ثبت‌نام واقعی کسب‌وکار در QuotePro.
 */
class AuthViewModel(
    private val authRepository: AuthRepository = QuoteProContainer.authRepository
) : ViewModel() {

    val session: StateFlow<UserSession?> = authRepository.session
    val expiredAccountNotice: StateFlow<String?> = authRepository.expiredAccountNotice

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun setRegisterMode(isRegister: Boolean) {
        _uiState.update {
            it.copy(
                isRegisterMode = isRegister,
                confirmPassword = if (isRegister) it.confirmPassword else "",
                errorMessage = null
            )
        }
    }

    fun onFullNameChange(value: String) = _uiState.update { it.copy(fullName = value, errorMessage = null) }
    fun onStoreNameChange(value: String) = _uiState.update { it.copy(storeName = value, errorMessage = null) }
    fun onGuildNameChange(value: String) = _uiState.update { it.copy(guildName = value, errorMessage = null) }
    fun onPhoneOrEmailChange(value: String) = _uiState.update { it.copy(phoneOrEmail = value, errorMessage = null) }

    fun onPasswordChange(value: String) = _uiState.update {
        it.copy(
            password = value,
            passwordEvaluation = PasswordStrengthValidator.evaluate(value),
            errorMessage = null
        )
    }

    fun onConfirmPasswordChange(value: String) = _uiState.update {
        it.copy(confirmPassword = value, errorMessage = null)
    }

    fun dismissExpiredAccountNotice() {
        authRepository.clearExpiredAccountNotice()
    }

    fun submitAuth() {
        val current = _uiState.value
        val passwordCheck = PasswordStrengthValidator.validate(current.password)
        if (passwordCheck.isFailure) {
            _uiState.update { it.copy(errorMessage = passwordCheck.exceptionOrNull()?.message) }
            return
        }
        if (current.isRegisterMode && current.password != current.confirmPassword) {
            _uiState.update { it.copy(errorMessage = "رمز عبور و تکرار آن یکسان نیستند.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = if (current.isRegisterMode) {
                authRepository.register(
                    fullName = current.fullName,
                    storeName = current.storeName,
                    guildName = current.guildName,
                    phoneOrEmail = current.phoneOrEmail,
                    password = current.password
                )
            } else {
                authRepository.signIn(
                    phoneOrEmail = current.phoneOrEmail,
                    password = current.password
                )
            }
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(
                        password = "",
                        confirmPassword = "",
                        passwordEvaluation = PasswordStrengthValidator.evaluate(""),
                        isLoading = false,
                        errorMessage = null
                    )
                } else {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message
                    )
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
        }
    }
}

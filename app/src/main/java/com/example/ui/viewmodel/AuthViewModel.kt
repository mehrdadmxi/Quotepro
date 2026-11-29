package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.di.QuoteProContainer
import com.example.domain.model.UserSession
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.StoreRepository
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
    val phoneOrEmail: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

/**
 * ViewModel صفحه ورود و ثبت‌نام (AuthScreen).
 */
class AuthViewModel(
    private val authRepository: AuthRepository = QuoteProContainer.authRepository,
    private val storeRepository: StoreRepository = QuoteProContainer.storeRepository
) : ViewModel() {

    val session: StateFlow<UserSession?> = authRepository.session

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun setRegisterMode(isRegister: Boolean) {
        _uiState.update { it.copy(isRegisterMode = isRegister, errorMessage = null) }
    }

    fun onFullNameChange(value: String) = _uiState.update { it.copy(fullName = value, errorMessage = null) }
    fun onStoreNameChange(value: String) = _uiState.update { it.copy(storeName = value, errorMessage = null) }
    fun onPhoneOrEmailChange(value: String) = _uiState.update { it.copy(phoneOrEmail = value, errorMessage = null) }
    fun onPasswordChange(value: String) = _uiState.update { it.copy(password = value, errorMessage = null) }

    fun submitAuth() {
        val current = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = if (current.isRegisterMode) {
                val reg = authRepository.register(
                    fullName = current.fullName,
                    storeName = current.storeName,
                    phoneOrEmail = current.phoneOrEmail,
                    password = current.password
                )
                if (reg.isSuccess) {
                    val existingStore = storeRepository.storeProfile.value
                    storeRepository.updateStoreProfile(
                        existingStore.copy(
                            storeName = current.storeName.trim(),
                            ownerName = current.fullName.trim(),
                            mobile = current.phoneOrEmail.trim()
                        )
                    )
                }
                reg
            } else {
                authRepository.signIn(
                    phoneOrEmail = current.phoneOrEmail,
                    password = current.password
                )
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = result.exceptionOrNull()?.message
                )
            }
        }
    }

    fun loginWithDemoAccount() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            authRepository.signInWithDemoAccount()
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
        }
    }
}

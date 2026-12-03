package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.di.QuoteProContainer
import com.example.domain.model.SubscriptionPlan
import com.example.domain.repository.AdminAccountSummary
import com.example.domain.repository.AdminRepository
import com.example.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AdminPanelUiState(
    val searchQuery: String = "",
    val accounts: List<AdminAccountSummary> = emptyList(),
    val totalUsersCount: Int = 0,
    val paidUsersCount: Int = 0,
    val totalDocumentsCount: Int = 0,
    val isAdminAuthorized: Boolean = false
)

/**
 * ViewModel پنل مدیریت سیستم (ادمین) جهت نظارت بر فروشگاه‌ها و فعال‌سازی اشتراک کاربران.
 */
class AdminViewModel(
    private val authRepository: AuthRepository = QuoteProContainer.authRepository,
    private val adminRepository: AdminRepository = QuoteProContainer.adminRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()

    val uiState: StateFlow<AdminPanelUiState> = combine(
        authRepository.session,
        adminRepository.accounts,
        searchQuery
    ) { session, allAccounts, query ->
        val isAdmin = session?.isAdmin == true
        val trimmed = query.trim()
        val nonAdminUsers = allAccounts.filter { !it.isAdmin }
        val filtered = if (!isAdmin) {
            emptyList()
        } else if (trimmed.isEmpty()) {
            allAccounts
        } else {
            allAccounts.filter { acc ->
                acc.fullName.contains(trimmed, ignoreCase = true) ||
                    acc.storeName.contains(trimmed, ignoreCase = true) ||
                    acc.guildName.contains(trimmed, ignoreCase = true) ||
                    acc.phoneOrEmail.contains(trimmed, ignoreCase = true)
            }
        }
        AdminPanelUiState(
            searchQuery = query,
            accounts = filtered,
            totalUsersCount = nonAdminUsers.size,
            paidUsersCount = nonAdminUsers.count { it.subscriptionState.activePlan != SubscriptionPlan.FREE },
            totalDocumentsCount = allAccounts.sumOf { it.documentsCount },
            isAdminAuthorized = isAdmin
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AdminPanelUiState(
            isAdminAuthorized = authRepository.session.value?.isAdmin == true
        )
    )

    fun refreshAccounts() {
        viewModelScope.launch {
            adminRepository.refreshAccounts()
        }
    }

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun setUserPlan(userId: String, plan: SubscriptionPlan) {
        viewModelScope.launch {
            val res = adminRepository.updateUserSubscription(userId, plan)
            _events.emit(
                res.exceptionOrNull()?.message
                    ?: "وضعیت اشتراک کاربر به «${plan.titleFa}» تغییر یافت."
            )
        }
    }

    fun resetUserQuota(userId: String) {
        viewModelScope.launch {
            val res = adminRepository.resetUserDailyQuota(userId)
            _events.emit(
                res.exceptionOrNull()?.message
                    ?: "سهمیه روزانه کاربر ریست شد."
            )
        }
    }
}

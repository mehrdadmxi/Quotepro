package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.di.QuoteProContainer
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionState
import com.example.domain.model.UserSession
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.PaymentGatewayService
import com.example.domain.repository.SubscriptionRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * وضعیت صفحه تنظیمات حساب و اشتراک.
 */
data class AccountSubscriptionUiState(
    val userSession: UserSession? = null,
    val subscriptionState: SubscriptionState = SubscriptionState(),
    val isPaymentGatewayConnected: Boolean = false
)

/**
 * ViewModel تنظیمات حساب کاربری و مدیریت اشتراک QuotePro.
 */
class SubscriptionViewModel(
    private val authRepository: AuthRepository = QuoteProContainer.authRepository,
    private val subscriptionRepository: SubscriptionRepository = QuoteProContainer.subscriptionRepository,
    private val paymentGatewayService: PaymentGatewayService = QuoteProContainer.paymentGatewayService
) : ViewModel() {

    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()

    val uiState: StateFlow<AccountSubscriptionUiState> = combine(
        authRepository.session,
        subscriptionRepository.subscriptionState
    ) { session, sub ->
        AccountSubscriptionUiState(
            userSession = session,
            subscriptionState = sub,
            isPaymentGatewayConnected = paymentGatewayService.isAvailableInCurrentVersion
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AccountSubscriptionUiState(
            userSession = authRepository.session.value,
            subscriptionState = subscriptionRepository.subscriptionState.value,
            isPaymentGatewayConnected = paymentGatewayService.isAvailableInCurrentVersion
        )
    )

    fun switchPlanForPrototypePreview(plan: SubscriptionPlan) {
        viewModelScope.launch {
            subscriptionRepository.switchPlanPreview(plan)
            _events.emit("حالت پیش‌نمایش آزمایشی به «${plan.titleFa}» تغییر یافت (بدون پرداخت آنلاین واقعی).")
        }
    }

    fun requestOnlineCheckout(plan: SubscriptionPlan) {
        viewModelScope.launch {
            val result = paymentGatewayService.initiatePlanCheckout(plan)
            _events.emit(
                result.exceptionOrNull()?.message
                    ?: "درگاه پرداخت آنلاین در نسخه آزمایشی متصل نشده است."
            )
        }
    }

    fun resetDemoDailyQuota() {
        viewModelScope.launch {
            subscriptionRepository.resetDemoQuota()
            _events.emit("سهمیه روزانه آزمایشی به ۱ سند باقیمانده بازنشانی شد.")
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
        }
    }
}

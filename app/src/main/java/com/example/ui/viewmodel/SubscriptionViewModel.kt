package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.di.QuoteProContainer
import com.example.domain.model.StoreProfile
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionState
import com.example.domain.model.UserSession
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.PaymentGatewayService
import com.example.domain.repository.StoreRepository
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
 * وضعیت صفحه حساب کاربری و پنل فروشگاه.
 */
data class AccountSubscriptionUiState(
    val userSession: UserSession? = null,
    val storeProfile: StoreProfile = StoreProfile(),
    val subscriptionState: SubscriptionState = SubscriptionState(),
    val isPaymentGatewayConnected: Boolean = false
)

/**
 * ViewModel حساب کاربری و وضعیت اشتراک QuotePro.
 */
class SubscriptionViewModel(
    private val authRepository: AuthRepository = QuoteProContainer.authRepository,
    private val storeRepository: StoreRepository = QuoteProContainer.storeRepository,
    private val subscriptionRepository: SubscriptionRepository = QuoteProContainer.subscriptionRepository,
    private val paymentGatewayService: PaymentGatewayService = QuoteProContainer.paymentGatewayService
) : ViewModel() {

    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()

    val uiState: StateFlow<AccountSubscriptionUiState> = combine(
        authRepository.session,
        storeRepository.storeProfile,
        subscriptionRepository.subscriptionState
    ) { session, store, sub ->
        AccountSubscriptionUiState(
            userSession = session,
            storeProfile = store,
            subscriptionState = sub,
            isPaymentGatewayConnected = paymentGatewayService.isAvailableInCurrentVersion
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AccountSubscriptionUiState(
            userSession = authRepository.session.value,
            storeProfile = storeRepository.storeProfile.value,
            subscriptionState = subscriptionRepository.subscriptionState.value,
            isPaymentGatewayConnected = paymentGatewayService.isAvailableInCurrentVersion
        )
    )

    fun requestOnlineCheckout(plan: SubscriptionPlan) {
        viewModelScope.launch {
            val result = paymentGatewayService.initiatePlanCheckout(plan)
            _events.emit(
                result.exceptionOrNull()?.message
                    ?: "درگاه پرداخت آنلاین هنوز متصل نشده است."
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
        }
    }
}

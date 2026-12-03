package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.di.QuoteProContainer
import com.example.domain.model.StoreProfile
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionState
import com.example.domain.model.UserSession
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.PaymentCheckoutSession
import com.example.domain.repository.PaymentGatewayService
import com.example.domain.repository.StoreRepository
import com.example.domain.repository.SubscriptionRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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
    val isPaymentGatewayConnected: Boolean = false,
    val isInitiatingPayment: Boolean = false,
    val isCheckingPayment: Boolean = false,
    val pendingCheckout: PaymentCheckoutSession? = null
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

    private val _openUrlEvents = MutableSharedFlow<String>()
    val openUrlEvents: SharedFlow<String> = _openUrlEvents.asSharedFlow()

    private val _pendingCheckout = MutableStateFlow<PaymentCheckoutSession?>(null)
    private val _isInitiatingPayment = MutableStateFlow(false)
    private val _isCheckingPayment = MutableStateFlow(false)

    val uiState: StateFlow<AccountSubscriptionUiState> = combine(
        authRepository.session,
        storeRepository.storeProfile,
        subscriptionRepository.subscriptionState,
        _pendingCheckout,
        combine(_isInitiatingPayment, _isCheckingPayment) { init, check -> init to check }
    ) { session, store, sub, pending, flags ->
        AccountSubscriptionUiState(
            userSession = session,
            storeProfile = store,
            subscriptionState = sub,
            isPaymentGatewayConnected = paymentGatewayService.isAvailableInCurrentVersion,
            isInitiatingPayment = flags.first,
            isCheckingPayment = flags.second,
            pendingCheckout = pending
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
        if (_isInitiatingPayment.value) return
        viewModelScope.launch {
            _isInitiatingPayment.value = true
            try {
                val result = paymentGatewayService.createPlanCheckout(plan)
                result.onSuccess { session ->
                    _pendingCheckout.value = session
                    _openUrlEvents.emit(session.checkoutUrl)
                    _events.emit("در حال انتقال به درگاه BluPay (${session.amountUsd} دلار)...")
                }.onFailure { err ->
                    _events.emit(err.message ?: "خطا در اتصال به درگاه پرداخت BluPay.")
                }
            } finally {
                _isInitiatingPayment.value = false
            }
        }
    }

    fun reopenPendingCheckout() {
        val url = _pendingCheckout.value?.checkoutUrl ?: return
        viewModelScope.launch {
            _openUrlEvents.emit(url)
        }
    }

    fun checkPendingPayment(silent: Boolean = false) {
        val orderId = _pendingCheckout.value?.orderId.orEmpty()
        if (orderId.isBlank() && silent) return
        if (_isCheckingPayment.value) return
        viewModelScope.launch {
            _isCheckingPayment.value = true
            try {
                val res = paymentGatewayService.checkOrderStatus(orderId)
                res.onSuccess { status ->
                    if (status.isPaid) {
                        _pendingCheckout.value = null
                        _events.emit(status.message.ifBlank { "پرداخت تایید شد و اشتراک شما فعال گردید." })
                    } else if (!silent) {
                        _events.emit(status.message.ifBlank { "پرداخت هنوز تایید نهایی نشده است." })
                    }
                }.onFailure { err ->
                    if (!silent) {
                        _events.emit(err.message ?: "خطا در بررسی وضعیت پرداخت.")
                    }
                }
            } finally {
                _isCheckingPayment.value = false
            }
        }
    }

    fun dismissPendingCheckout() {
        _pendingCheckout.value = null
    }

    fun signOut() {
        viewModelScope.launch {
            _pendingCheckout.value = null
            authRepository.signOut()
        }
    }
}

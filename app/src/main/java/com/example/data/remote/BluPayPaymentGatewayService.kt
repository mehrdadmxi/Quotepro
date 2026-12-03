package com.example.data.remote

import com.example.data.mock.WorkspaceCoordinator
import com.example.domain.model.SubscriptionPlan
import com.example.domain.repository.PaymentCheckoutSession
import com.example.domain.repository.PaymentGatewayService
import com.example.domain.repository.PaymentOrderStatus

/**
 * سرویس پرداخت آنلاین اشتراک QuotePro متصل به درگاه BluPay POS از طریق بک‌اند quotepro.ir.
 */
class BluPayPaymentGatewayService(
    private val coordinator: WorkspaceCoordinator,
    private val cloudService: CloudAccountService
) : PaymentGatewayService {

    override val isAvailableInCurrentVersion: Boolean = true

    override suspend fun initiatePlanCheckout(plan: SubscriptionPlan): Result<String> {
        return createPlanCheckout(plan).map { it.checkoutUrl }
    }

    override suspend fun createPlanCheckout(plan: SubscriptionPlan): Result<PaymentCheckoutSession> {
        if (plan == SubscriptionPlan.FREE) {
            return Result.failure(IllegalArgumentException("پلن پایه رایگان است و نیازی به پرداخت ندارد."))
        }
        val token = coordinator.activeAuthToken()?.takeIf { it.isNotBlank() }
            ?: return Result.failure(
                IllegalStateException("برای پرداخت آنلاین و همگام‌سازی اشتراک، با اینترنت وارد حساب کاربری خود شوید.")
            )

        return when (val res = cloudService.createPaymentCheckout(token, plan)) {
            is CloudCallResult.Success -> {
                val url = res.value.checkoutUrl
                if (!url.startsWith("https://")) {
                    Result.failure(IllegalStateException("نشانی درگاه پرداخت معتبر نیست."))
                } else {
                    Result.success(
                        PaymentCheckoutSession(
                            orderId = res.value.orderId,
                            plan = res.value.plan,
                            amountUsd = res.value.amountUsd,
                            checkoutUrl = url
                        )
                    )
                }
            }
            is CloudCallResult.ServerError -> Result.failure(IllegalStateException(res.message))
            is CloudCallResult.NetworkFailure -> Result.failure(IllegalStateException(res.message))
        }
    }

    override suspend fun checkOrderStatus(orderId: String): Result<PaymentOrderStatus> {
        val token = coordinator.activeAuthToken()?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("نشست کاربری ابری فعال نیست."))

        return when (
            val res = cloudService.checkPaymentOrder(
                token = token,
                orderId = orderId,
                localPasswordHash = coordinator.activePasswordHash(),
                storage = coordinator.localStorage()
            )
        ) {
            is CloudCallResult.Success -> {
                res.value.workspace?.let { coordinator.applySyncedWorkspace(it) }
                Result.success(
                    PaymentOrderStatus(
                        isPaid = res.value.isPaid,
                        plan = res.value.plan,
                        message = if (res.value.isPaid) {
                            "پرداخت تایید شد و اشتراک شما با موفقیت فعال گردید."
                        } else {
                            "پرداخت هنوز از سمت درگاه BluPay تایید نهایی نشده است."
                        }
                    )
                )
            }
            is CloudCallResult.ServerError -> Result.failure(IllegalStateException(res.message))
            is CloudCallResult.NetworkFailure -> Result.failure(IllegalStateException(res.message))
        }
    }
}

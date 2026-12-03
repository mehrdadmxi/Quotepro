package com.example.domain.repository

import com.example.domain.model.CatalogItem
import com.example.domain.model.Customer
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentTemplate
import com.example.domain.model.QuoteDocument
import com.example.domain.model.SignatureStroke
import com.example.domain.model.StoreProfile
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionState
import com.example.domain.model.UserSession
import kotlinx.coroutines.flow.StateFlow

/**
 * قرارداد مخزن احراز هویت کاربران.
 * در فاز بعدی با Firebase Auth (شماره موبایل یا ایمیل) جایگزین می‌شود.
 */
interface AuthRepository {
    val session: StateFlow<UserSession?>
    val expiredAccountNotice: StateFlow<String?>
    fun clearExpiredAccountNotice()
    suspend fun signIn(phoneOrEmail: String, password: String): Result<UserSession>
    suspend fun register(
        fullName: String,
        storeName: String,
        guildName: String,
        phoneOrEmail: String,
        password: String
    ): Result<UserSession>
    suspend fun signOut()
}

/**
 * قرارداد مخزن اطلاعات فروشگاه، صنف، لوگو، مهر و امضای فروشنده.
 */
interface StoreRepository {
    val storeProfile: StateFlow<StoreProfile>
    suspend fun updateStoreProfile(profile: StoreProfile)
}

/**
 * قرارداد مخزن مدیریت مشتریان.
 */
interface CustomerRepository {
    val customers: StateFlow<List<Customer>>
    suspend fun upsertCustomer(customer: Customer)
    suspend fun deleteCustomer(customerId: String)
}

/**
 * قرارداد مخزن مدیریت کالاها و خدمات.
 */
interface CatalogRepository {
    val items: StateFlow<List<CatalogItem>>
    suspend fun upsertItem(item: CatalogItem)
    suspend fun deleteItem(itemId: String)
}

/**
 * قرارداد مخزن پیش‌فاکتورها، فاکتورها و قالب‌های سند.
 */
interface DocumentRepository {
    val documents: StateFlow<List<QuoteDocument>>
    val templates: StateFlow<List<DocumentTemplate>>
    suspend fun saveDocument(document: QuoteDocument)
    suspend fun updateStatus(documentId: String, newStatus: DocumentStatus)
    suspend fun convertProformaToInvoice(documentId: String)
    suspend fun updateSignature(
        documentId: String,
        strokes: List<SignatureStroke>,
        signerName: String,
        signedAtShamsi: String
    )
    suspend fun updateTemplate(documentId: String, templateId: String)
    suspend fun deleteDocument(documentId: String)
    fun nextDocumentNumber(): String
}

/**
 * قرارداد مخزن مدیریت اشتراک و سهمیه روزانه.
 */
interface SubscriptionRepository {
    val subscriptionState: StateFlow<SubscriptionState>
    suspend fun consumeDailyQuotaIfApplicable(): Result<Unit>
    suspend fun switchPlanPreview(plan: SubscriptionPlan)
}

/**
 * قرارداد سرویس تولید خروجی PDF فارسی (برای توسعه آتی).
 */
interface PdfExportService {
    val isAvailableInCurrentVersion: Boolean
    suspend fun exportDocumentToPdf(document: QuoteDocument, store: StoreProfile): Result<String>
}

/**
 * قرارداد سرویس ساخت لینک تأیید آنلاین مشتری (برای توسعه آتی با Firebase Hosting / Dynamic Links).
 */
interface OnlineVerificationLinkService {
    val isAvailableInCurrentVersion: Boolean
    suspend fun generateVerificationLink(documentId: String): Result<String>
}

data class PaymentCheckoutSession(
    val orderId: String,
    val plan: SubscriptionPlan,
    val amountUsd: String,
    val checkoutUrl: String
)

data class PaymentOrderStatus(
    val isPaid: Boolean,
    val plan: SubscriptionPlan? = null,
    val message: String = ""
)

/**
 * قرارداد درگاه پرداخت آنلاین اشتراک (متصل به BluPay POS).
 */
interface PaymentGatewayService {
    val isAvailableInCurrentVersion: Boolean
    suspend fun initiatePlanCheckout(plan: SubscriptionPlan): Result<String>
    suspend fun createPlanCheckout(plan: SubscriptionPlan): Result<PaymentCheckoutSession> {
        return initiatePlanCheckout(plan).map { url ->
            PaymentCheckoutSession(
                orderId = "",
                plan = plan,
                amountUsd = if (plan == SubscriptionPlan.YEARLY) "5.00" else "0.67",
                checkoutUrl = url
            )
        }
    }
    suspend fun checkOrderStatus(orderId: String): Result<PaymentOrderStatus> {
        return Result.success(PaymentOrderStatus(isPaid = false))
    }
}

/**
 * خلاصه اطلاعات یک کاربر/فروشگاه برای نمایش در پنل مدیریت (ادمین).
 */
data class AdminAccountSummary(
    val userId: String,
    val fullName: String,
    val phoneOrEmail: String,
    val storeName: String,
    val guildName: String,
    val documentsCount: Int,
    val customersCount: Int,
    val subscriptionState: SubscriptionState,
    val isAdmin: Boolean,
    val createdAtShamsi: String = "",
    val lastLoginAtShamsi: String = "",
    val lastLoginAtMillis: Long = 0L
)

/**
 * قرارداد مخزن پنل ادمین جهت مشاهده کاربران و فعال‌سازی یا تغییر اشتراک آن‌ها.
 */
interface AdminRepository {
    val accounts: StateFlow<List<AdminAccountSummary>>
    suspend fun refreshAccounts() {}
    suspend fun updateUserSubscription(targetUserId: String, plan: SubscriptionPlan): Result<Unit>
    suspend fun resetUserDailyQuota(targetUserId: String): Result<Unit>
}

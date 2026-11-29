package com.example.data.mock

import com.example.core.util.ShamsiDateUtils
import com.example.domain.model.CatalogItem
import com.example.domain.model.Customer
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentTemplate
import com.example.domain.model.DocumentType
import com.example.domain.model.QuoteDocument
import com.example.domain.model.SignatureStroke
import com.example.domain.model.StoreProfile
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionState
import com.example.domain.model.UserSession
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.CatalogRepository
import com.example.domain.repository.CustomerRepository
import com.example.domain.repository.DocumentRepository
import com.example.domain.repository.OnlineVerificationLinkService
import com.example.domain.repository.PaymentGatewayService
import com.example.domain.repository.PdfExportService
import com.example.domain.repository.StoreRepository
import com.example.domain.repository.SubscriptionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicInteger

/**
 * پیاده‌سازی آزمایشی مخزن احراز هویت در حافظه.
 */
class MockAuthRepository : AuthRepository {
    // به صورت پیش‌فرض برای ورود روان در نسخه اولیه قابل دسترسی است و با خروج به صفحه ورود می‌رود.
    private val _session = MutableStateFlow<UserSession?>(null)
    override val session: StateFlow<UserSession?> = _session.asStateFlow()

    override suspend fun signIn(phoneOrEmail: String, password: String): Result<UserSession> {
        if (phoneOrEmail.isBlank() || password.length < 4) {
            return Result.failure(IllegalArgumentException("شماره موبایل/ایمیل و رمز عبور حداقل ۴ کاراکتر را وارد کنید."))
        }
        val loggedIn = UserSession(
            userId = "usr_demo_01",
            fullName = "امیرحسین رضایی",
            phoneOrEmail = phoneOrEmail.trim(),
            isLoggedIn = true
        )
        _session.value = loggedIn
        return Result.success(loggedIn)
    }

    override suspend fun register(
        fullName: String,
        storeName: String,
        phoneOrEmail: String,
        password: String
    ): Result<UserSession> {
        if (fullName.isBlank() || storeName.isBlank() || phoneOrEmail.isBlank() || password.length < 4) {
            return Result.failure(IllegalArgumentException("لطفاً تمامی فیلدهای ثبت‌نام را به صورت کامل وارد نمایید."))
        }
        val registered = UserSession(
            userId = "usr_${System.currentTimeMillis()}",
            fullName = fullName.trim(),
            phoneOrEmail = phoneOrEmail.trim(),
            isLoggedIn = true
        )
        _session.value = registered
        return Result.success(registered)
    }

    override suspend fun signInWithDemoAccount(): UserSession {
        val demo = UserSession(
            userId = "usr_demo_01",
            fullName = "امیرحسین رضایی",
            phoneOrEmail = "۰۹۱۲۳۴۵۶۷۸۹",
            isLoggedIn = true
        )
        _session.value = demo
        return demo
    }

    override suspend fun signOut() {
        _session.value = null
    }
}

/**
 * پیاده‌سازی آزمایشی مخزن اطلاعات فروشگاه.
 */
class MockStoreRepository : StoreRepository {
    private val _storeProfile = MutableStateFlow(SampleDataSeed.defaultStoreProfile)
    override val storeProfile: StateFlow<StoreProfile> = _storeProfile.asStateFlow()

    override suspend fun updateStoreProfile(profile: StoreProfile) {
        _storeProfile.value = profile
    }
}

/**
 * پیاده‌سازی آزمایشی مخزن مشتریان.
 */
class MockCustomerRepository : CustomerRepository {
    private val _customers = MutableStateFlow(SampleDataSeed.sampleCustomers)
    override val customers: StateFlow<List<Customer>> = _customers.asStateFlow()

    override suspend fun upsertCustomer(customer: Customer) {
        _customers.update { current ->
            val exists = current.any { it.id == customer.id }
            if (exists) {
                current.map { if (it.id == customer.id) customer else it }
            } else {
                listOf(customer) + current
            }
        }
    }

    override suspend fun deleteCustomer(customerId: String) {
        _customers.update { current -> current.filterNot { it.id == customerId } }
    }
}

/**
 * پیاده‌سازی آزمایشی مخزن کالاها و خدمات.
 */
class MockCatalogRepository : CatalogRepository {
    private val _items = MutableStateFlow(SampleDataSeed.sampleCatalogItems)
    override val items: StateFlow<List<CatalogItem>> = _items.asStateFlow()

    override suspend fun upsertItem(item: CatalogItem) {
        _items.update { current ->
            val exists = current.any { it.id == item.id }
            if (exists) {
                current.map { if (it.id == item.id) item else it }
            } else {
                listOf(item) + current
            }
        }
    }

    override suspend fun deleteItem(itemId: String) {
        _items.update { current -> current.filterNot { it.id == itemId } }
    }
}

/**
 * پیاده‌سازی آزمایشی مخزن پیش‌فاکتورها و فاکتورها.
 */
class MockDocumentRepository : DocumentRepository {
    private val _documents = MutableStateFlow(SampleDataSeed.buildInitialDocuments())
    override val documents: StateFlow<List<QuoteDocument>> = _documents.asStateFlow()

    private val _templates = MutableStateFlow(SampleDataSeed.sampleTemplates)
    override val templates: StateFlow<List<DocumentTemplate>> = _templates.asStateFlow()

    private val sequenceCounter = AtomicInteger(1005)

    override suspend fun saveDocument(document: QuoteDocument) {
        _documents.update { current ->
            val exists = current.any { it.id == document.id }
            if (exists) {
                current.map { if (it.id == document.id) document else it }
            } else {
                listOf(document) + current
            }
        }
    }

    override suspend fun updateStatus(documentId: String, newStatus: DocumentStatus) {
        _documents.update { current ->
            current.map { doc ->
                if (doc.id == documentId) doc.copy(status = newStatus) else doc
            }
        }
    }

    override suspend fun convertProformaToInvoice(documentId: String) {
        _documents.update { current ->
            current.map { doc ->
                if (doc.id == documentId) {
                    val newNumber = doc.documentNumber.replace("QP-", "INV-")
                    doc.copy(
                        type = DocumentType.INVOICE,
                        status = DocumentStatus.CONVERTED,
                        documentNumber = newNumber
                    )
                } else {
                    doc
                }
            }
        }
    }

    override suspend fun updateSignature(
        documentId: String,
        strokes: List<SignatureStroke>,
        signerName: String,
        signedAtShamsi: String
    ) {
        _documents.update { current ->
            current.map { doc ->
                if (doc.id == documentId) {
                    doc.copy(
                        signatureStrokes = strokes,
                        signerName = signerName,
                        signedAtShamsi = signedAtShamsi
                    )
                } else {
                    doc
                }
            }
        }
    }

    override suspend fun updateTemplate(documentId: String, templateId: String) {
        _documents.update { current ->
            current.map { doc ->
                if (doc.id == documentId) doc.copy(templateId = templateId) else doc
            }
        }
    }

    override suspend fun deleteDocument(documentId: String) {
        _documents.update { current -> current.filterNot { it.id == documentId } }
    }

    override fun nextDocumentNumber(): String {
        val next = sequenceCounter.getAndIncrement()
        val year = ShamsiDateUtils.today().year
        return ShamsiDateUtils.toPersianDigits("QP-$year-$next")
    }
}

/**
 * پیاده‌سازی آزمایشی مخزن اشتراک و سهمیه روزانه.
 */
class MockSubscriptionRepository : SubscriptionRepository {
    private val _subscriptionState = MutableStateFlow(
        SubscriptionState(
            activePlan = SubscriptionPlan.FREE,
            dailyFreeLimit = 1,
            finalizedTodayCount = 0,
            planExpiryShamsi = "نامحدود (پلن پایه)"
        )
    )
    override val subscriptionState: StateFlow<SubscriptionState> = _subscriptionState.asStateFlow()

    override suspend fun consumeDailyQuotaIfApplicable(): Result<Unit> {
        val current = _subscriptionState.value
        if (current.activePlan == SubscriptionPlan.FREE && current.finalizedTodayCount >= current.dailyFreeLimit) {
            return Result.failure(
                IllegalStateException("سهمیه نهایی‌سازی رایگان امروز (۱ سند) به پایان رسیده است. می‌توانید سند را به عنوان پیش‌نویس ذخیره کنید یا اشتراک خود را ارتقا دهید.")
            )
        }
        if (current.activePlan == SubscriptionPlan.FREE) {
            _subscriptionState.value = current.copy(finalizedTodayCount = current.finalizedTodayCount + 1)
        }
        return Result.success(Unit)
    }

    override suspend fun switchPlanPreview(plan: SubscriptionPlan) {
        val expiry = when (plan) {
            SubscriptionPlan.FREE -> "نامحدود (پلن پایه)"
            SubscriptionPlan.MONTHLY -> ShamsiDateUtils.addDaysFromToday(30).toNumericString()
            SubscriptionPlan.YEARLY -> ShamsiDateUtils.addDaysFromToday(365).toNumericString()
        }
        _subscriptionState.update {
            it.copy(
                activePlan = plan,
                planExpiryShamsi = expiry
            )
        }
    }

    override suspend fun resetDemoQuota() {
        _subscriptionState.update { it.copy(finalizedTodayCount = 0) }
    }
}

/**
 * پیاده‌سازی‌های آماده برای اتصال آتی به موتور PDF، لینک تأیید آنلاین و درگاه پرداخت.
 */
class PendingPdfExportService : PdfExportService {
    override val isAvailableInCurrentVersion: Boolean = false
    override suspend fun exportDocumentToPdf(document: QuoteDocument, store: StoreProfile): Result<String> {
        return Result.failure(UnsupportedOperationException("موتور تولید PDF فارسی در فاز اتصال به سرور و ذخیره‌ساز ابری فعال خواهد شد."))
    }
}

class PendingOnlineVerificationService : OnlineVerificationLinkService {
    override val isAvailableInCurrentVersion: Boolean = false
    override suspend fun generateVerificationLink(documentId: String): Result<String> {
        return Result.failure(UnsupportedOperationException("سرویس لینک تأیید آنلاین پس از اتصال به Firebase Hosting فعال می‌شود."))
    }
}

class PendingPaymentGatewayService : PaymentGatewayService {
    override val isAvailableInCurrentVersion: Boolean = false
    override suspend fun initiatePlanCheckout(plan: SubscriptionPlan): Result<String> {
        return Result.failure(UnsupportedOperationException("اتصال به درگاه پرداخت آنلاین در نسخه تجاری آتی فعال خواهد شد."))
    }
}

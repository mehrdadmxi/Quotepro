package com.example.data.mock

import com.example.core.util.ShamsiDateUtils
import com.example.data.local.LocalAccountStorage
import com.example.data.local.StoredUserWorkspace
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
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/**
 * هماهنگ‌کننده فضای کاری مجزا برای هر کاربر ثبت‌نام‌شده.
 * در اندروید داده‌ها در SharedPreferences ذخیره می‌شوند و در تست‌های واحد در حافظه کار می‌کنند.
 */
class WorkspaceCoordinator(private val storage: LocalAccountStorage? = null) {
    private val workspaces = mutableMapOf<String, StoredUserWorkspace>()
    private var activeUserId: String? = null

    val sessionFlow = MutableStateFlow<UserSession?>(null)
    val storeProfileFlow = MutableStateFlow(StoreProfile())
    val customersFlow = MutableStateFlow<List<Customer>>(emptyList())
    val catalogFlow = MutableStateFlow<List<CatalogItem>>(emptyList())
    val documentsFlow = MutableStateFlow<List<QuoteDocument>>(emptyList())
    val subscriptionFlow = MutableStateFlow(SubscriptionState())
    val sequenceCounter = AtomicInteger(1001)

    init {
        if (storage != null) {
            workspaces.putAll(storage.loadAllWorkspaces())
            val savedUid = storage.getActiveUserId()
            if (savedUid != null && workspaces.containsKey(savedUid)) {
                activateWorkspace(savedUid)
            }
        }
    }

    private fun normalizeKey(phoneOrEmail: String): String =
        ShamsiDateUtils.toEnglishDigits(phoneOrEmail).trim().lowercase()

    private fun hashPassword(password: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(password.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun activateWorkspace(userId: String) {
        val ws = workspaces[userId] ?: return
        activeUserId = userId
        sessionFlow.value = ws.toUserSession()
        storeProfileFlow.value = ws.storeProfile
        customersFlow.value = ws.customers
        catalogFlow.value = ws.catalogItems
        documentsFlow.value = ws.documents
        subscriptionFlow.value = ws.subscriptionState
        sequenceCounter.set(ws.nextSequence.coerceAtLeast(1001))
        storage?.setActiveUserId(userId)
    }

    fun persistCurrentWorkspace() {
        val uid = activeUserId ?: return
        val existing = workspaces[uid] ?: return
        workspaces[uid] = existing.copy(
            storeProfile = storeProfileFlow.value,
            customers = customersFlow.value,
            catalogItems = catalogFlow.value,
            documents = documentsFlow.value,
            nextSequence = sequenceCounter.get(),
            subscriptionState = subscriptionFlow.value,
            lastQuotaDay = ShamsiDateUtils.today().toNumericString()
        )
        storage?.saveAllWorkspaces(workspaces)
    }

    fun copyMediaToStorage(uriString: String?, prefix: String): String? {
        if (uriString.isNullOrBlank()) return null
        return storage?.copyImageUriToInternalStorage(uriString, prefix) ?: uriString
    }

    fun register(
        fullName: String,
        storeName: String,
        guildName: String,
        phoneOrEmail: String,
        password: String
    ): Result<UserSession> {
        val cleanName = fullName.trim()
        val cleanStore = storeName.trim()
        val cleanGuild = guildName.trim()
        val cleanContact = phoneOrEmail.trim()
        val key = normalizeKey(cleanContact)

        if (cleanName.isBlank() || cleanStore.isBlank() || cleanGuild.isBlank() || key.isBlank() || password.length < 4) {
            return Result.failure(
                IllegalArgumentException("لطفاً نام مدیر، نام فروشگاه، نام صنف، شماره تماس/ایمیل و رمز عبور (حداقل ۴ کاراکتر) را وارد کنید.")
            )
        }
        if (workspaces.values.any { it.normalizedKey == key }) {
            return Result.failure(
                IllegalArgumentException("این شماره موبایل یا ایمیل قبلاً ثبت‌نام شده است. لطفاً وارد حساب شوید.")
            )
        }

        val uid = "usr_${System.currentTimeMillis()}"
        val ws = StoredUserWorkspace(
            userId = uid,
            fullName = cleanName,
            phoneOrEmail = cleanContact,
            normalizedKey = key,
            passwordHash = hashPassword(password),
            storeProfile = StoreProfile(
                storeName = cleanStore,
                guildName = cleanGuild,
                ownerName = cleanName,
                mobile = cleanContact,
                defaultNotes = ""
            )
        )
        workspaces[uid] = ws
        activateWorkspace(uid)
        storage?.saveAllWorkspaces(workspaces)
        return Result.success(ws.toUserSession())
    }

    fun signIn(phoneOrEmail: String, password: String): Result<UserSession> {
        val key = normalizeKey(phoneOrEmail)
        if (key.isBlank() || password.length < 4) {
            return Result.failure(IllegalArgumentException("شماره موبایل/ایمیل و رمز عبور حداقل ۴ کاراکتر را وارد کنید."))
        }
        val matched = workspaces.values.firstOrNull { it.normalizedKey == key }
            ?: return Result.failure(IllegalArgumentException("حسابی با این مشخصات یافت نشد. لطفاً ابتدا ثبت‌نام کنید."))
        if (matched.passwordHash != hashPassword(password)) {
            return Result.failure(IllegalArgumentException("رمز عبور نادرست است."))
        }
        activateWorkspace(matched.userId)
        return Result.success(matched.toUserSession())
    }

    fun signOut() {
        persistCurrentWorkspace()
        activeUserId = null
        sessionFlow.value = null
        storeProfileFlow.value = StoreProfile()
        customersFlow.value = emptyList()
        catalogFlow.value = emptyList()
        documentsFlow.value = emptyList()
        subscriptionFlow.value = SubscriptionState()
        sequenceCounter.set(1001)
        storage?.setActiveUserId(null)
    }
}

class MockAuthRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : AuthRepository {
    override val session: StateFlow<UserSession?> = coordinator.sessionFlow.asStateFlow()

    override suspend fun signIn(phoneOrEmail: String, password: String): Result<UserSession> =
        coordinator.signIn(phoneOrEmail, password)

    override suspend fun register(
        fullName: String,
        storeName: String,
        guildName: String,
        phoneOrEmail: String,
        password: String
    ): Result<UserSession> = coordinator.register(fullName, storeName, guildName, phoneOrEmail, password)

    override suspend fun signOut() {
        coordinator.signOut()
    }
}

class MockStoreRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : StoreRepository {
    override val storeProfile: StateFlow<StoreProfile> = coordinator.storeProfileFlow.asStateFlow()

    override suspend fun updateStoreProfile(profile: StoreProfile) {
        val persistedLogo = coordinator.copyMediaToStorage(profile.logoUri, "logo")
        val persistedStamp = coordinator.copyMediaToStorage(profile.stampUri, "stamp")
        val persistedSig = coordinator.copyMediaToStorage(profile.sellerSignatureUri, "seller_sig")
        coordinator.storeProfileFlow.value = profile.copy(
            logoUri = persistedLogo,
            stampUri = persistedStamp,
            sellerSignatureUri = persistedSig
        )
        coordinator.persistCurrentWorkspace()
    }
}

class MockCustomerRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : CustomerRepository {
    override val customers: StateFlow<List<Customer>> = coordinator.customersFlow.asStateFlow()

    override suspend fun upsertCustomer(customer: Customer) {
        coordinator.customersFlow.update { current ->
            val exists = current.any { it.id == customer.id }
            if (exists) {
                current.map { if (it.id == customer.id) customer else it }
            } else {
                listOf(customer) + current
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun deleteCustomer(customerId: String) {
        coordinator.customersFlow.update { current -> current.filterNot { it.id == customerId } }
        coordinator.persistCurrentWorkspace()
    }
}

class MockCatalogRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : CatalogRepository {
    override val items: StateFlow<List<CatalogItem>> = coordinator.catalogFlow.asStateFlow()

    override suspend fun upsertItem(item: CatalogItem) {
        coordinator.catalogFlow.update { current ->
            val exists = current.any { it.id == item.id }
            if (exists) {
                current.map { if (it.id == item.id) item else it }
            } else {
                listOf(item) + current
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun deleteItem(itemId: String) {
        coordinator.catalogFlow.update { current -> current.filterNot { it.id == itemId } }
        coordinator.persistCurrentWorkspace()
    }
}

class MockDocumentRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : DocumentRepository {
    override val documents: StateFlow<List<QuoteDocument>> = coordinator.documentsFlow.asStateFlow()

    private val _templates = MutableStateFlow(DocumentTemplatesCatalog.templates)
    override val templates: StateFlow<List<DocumentTemplate>> = _templates.asStateFlow()

    override suspend fun saveDocument(document: QuoteDocument) {
        coordinator.documentsFlow.update { current ->
            val exists = current.any { it.id == document.id }
            if (exists) {
                current.map { if (it.id == document.id) document else it }
            } else {
                listOf(document) + current
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun updateStatus(documentId: String, newStatus: DocumentStatus) {
        coordinator.documentsFlow.update { current ->
            current.map { doc ->
                if (doc.id == documentId) doc.copy(status = newStatus) else doc
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun convertProformaToInvoice(documentId: String) {
        coordinator.documentsFlow.update { current ->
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
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun updateSignature(
        documentId: String,
        strokes: List<SignatureStroke>,
        signerName: String,
        signedAtShamsi: String
    ) {
        coordinator.documentsFlow.update { current ->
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
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun updateTemplate(documentId: String, templateId: String) {
        coordinator.documentsFlow.update { current ->
            current.map { doc ->
                if (doc.id == documentId) doc.copy(templateId = templateId) else doc
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun deleteDocument(documentId: String) {
        coordinator.documentsFlow.update { current -> current.filterNot { it.id == documentId } }
        coordinator.persistCurrentWorkspace()
    }

    override fun nextDocumentNumber(): String {
        val next = coordinator.sequenceCounter.getAndIncrement()
        coordinator.persistCurrentWorkspace()
        val year = ShamsiDateUtils.today().year
        return ShamsiDateUtils.toPersianDigits("QP-$year-$next")
    }
}

class MockSubscriptionRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : SubscriptionRepository {
    override val subscriptionState: StateFlow<SubscriptionState> = coordinator.subscriptionFlow.asStateFlow()

    override suspend fun consumeDailyQuotaIfApplicable(): Result<Unit> {
        val current = coordinator.subscriptionFlow.value
        if (current.activePlan == SubscriptionPlan.FREE && current.finalizedTodayCount >= current.dailyFreeLimit) {
            return Result.failure(
                IllegalStateException("سهمیه نهایی‌سازی رایگان امروز (۱ سند) به پایان رسیده است. می‌توانید سند را به عنوان پیش‌نویس ذخیره کنید یا اشتراک خود را ارتقا دهید.")
            )
        }
        if (current.activePlan == SubscriptionPlan.FREE) {
            coordinator.subscriptionFlow.value = current.copy(finalizedTodayCount = current.finalizedTodayCount + 1)
            coordinator.persistCurrentWorkspace()
        }
        return Result.success(Unit)
    }

    override suspend fun switchPlanPreview(plan: SubscriptionPlan) {
        val expiry = when (plan) {
            SubscriptionPlan.FREE -> "نامحدود (پلن پایه)"
            SubscriptionPlan.MONTHLY -> ShamsiDateUtils.addDaysFromToday(30).toNumericString()
            SubscriptionPlan.YEARLY -> ShamsiDateUtils.addDaysFromToday(365).toNumericString()
        }
        coordinator.subscriptionFlow.update {
            it.copy(
                activePlan = plan,
                planExpiryShamsi = expiry
            )
        }
        coordinator.persistCurrentWorkspace()
    }
}

class PendingPdfExportService : PdfExportService {
    override val isAvailableInCurrentVersion: Boolean = false
    override suspend fun exportDocumentToPdf(document: QuoteDocument, store: StoreProfile): Result<String> {
        return Result.failure(UnsupportedOperationException("از دکمه خروجی PDF / چاپ در پیش‌نمایش سند استفاده کنید."))
    }
}

class PendingOnlineVerificationService : OnlineVerificationLinkService {
    override val isAvailableInCurrentVersion: Boolean = false
    override suspend fun generateVerificationLink(documentId: String): Result<String> {
        return Result.failure(UnsupportedOperationException("سرویس لینک تأیید آنلاین هنوز فعال نشده است."))
    }
}

class PendingPaymentGatewayService : PaymentGatewayService {
    override val isAvailableInCurrentVersion: Boolean = false
    override suspend fun initiatePlanCheckout(plan: SubscriptionPlan): Result<String> {
        return Result.failure(UnsupportedOperationException("درگاه پرداخت آنلاین هنوز به این نسخه متصل نشده است."))
    }
}

package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.ShamsiDateUtils
import com.example.data.remote.XingchiGptQuoteService
import com.example.di.QuoteProContainer
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentTemplate
import com.example.domain.model.DocumentType
import com.example.domain.model.QuoteDocument
import com.example.domain.model.SignatureStroke
import com.example.domain.model.StoreProfile
import com.example.domain.model.SubscriptionState
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.DocumentRepository
import com.example.domain.repository.OnlineVerificationLinkService
import com.example.domain.repository.PdfExportService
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
 * فیلترهای فهرست پیش‌فاکتورها و فاکتورها.
 */
enum class DocumentListFilter(val labelFa: String) {
    ALL("همه"),
    PROFORMA("پیش‌فاکتورها"),
    INVOICE("فاکتورها"),
    APPROVED("تأییدشده"),
    DRAFT("پیش‌نویس")
}

/**
 * وضعیت جامع فهرست اسناد، جزئیات و قالب‌ها.
 */
data class DocumentsUiState(
    val searchQuery: String = "",
    val activeFilter: DocumentListFilter = DocumentListFilter.ALL,
    val documents: List<QuoteDocument> = emptyList(),
    val allDocuments: List<QuoteDocument> = emptyList(),
    val templates: List<DocumentTemplate> = emptyList(),
    val storeProfile: StoreProfile,
    val subscriptionState: SubscriptionState,
    val isAdmin: Boolean = false
)

/**
 * ViewModel مدیریت فهرست اسناد، مشاهده جزئیات و انتخاب قالب سند.
 */
class DocumentsViewModel(
    private val documentRepository: DocumentRepository = QuoteProContainer.documentRepository,
    private val storeRepository: StoreRepository = QuoteProContainer.storeRepository,
    private val subscriptionRepository: SubscriptionRepository = QuoteProContainer.subscriptionRepository,
    private val authRepository: AuthRepository = QuoteProContainer.authRepository,
    private val pdfExportService: PdfExportService = QuoteProContainer.pdfExportService,
    private val onlineVerificationLinkService: OnlineVerificationLinkService = QuoteProContainer.onlineVerificationLinkService,
    private val aiQuoteService: XingchiGptQuoteService = QuoteProContainer.xingchiGptQuoteService
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val activeFilter = MutableStateFlow(DocumentListFilter.ALL)

    private val _aiMessageResult = MutableStateFlow<String?>(null)
    val aiMessageResult: StateFlow<String?> = _aiMessageResult

    private val _isDraftingAiMessage = MutableStateFlow(false)
    val isDraftingAiMessage: StateFlow<Boolean> = _isDraftingAiMessage

    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()

    val uiState: StateFlow<DocumentsUiState> = combine(
        documentRepository.documents,
        documentRepository.templates,
        storeRepository.storeProfile,
        combine(subscriptionRepository.subscriptionState, authRepository.session) { s, sess ->
            s to (sess?.isAdmin == true)
        },
        combine(searchQuery, activeFilter) { q, f -> q to f }
    ) { docs, templates, store, (sub, isAdmin), (query, filter) ->
        val trimmed = query.trim()
        val sorted = docs.sortedByDescending { it.createdAtMillis }
        val filtered = sorted.filter { doc ->
            val matchesFilter = when (filter) {
                DocumentListFilter.ALL -> true
                DocumentListFilter.PROFORMA -> doc.type == DocumentType.PROFORMA
                DocumentListFilter.INVOICE -> doc.type == DocumentType.INVOICE
                DocumentListFilter.APPROVED -> doc.status == DocumentStatus.APPROVED || doc.status == DocumentStatus.CONVERTED
                DocumentListFilter.DRAFT -> doc.status == DocumentStatus.DRAFT
            }
            val matchesQuery = trimmed.isEmpty() ||
                doc.documentNumber.contains(trimmed, ignoreCase = true) ||
                doc.customer.fullName.contains(trimmed, ignoreCase = true) ||
                doc.customer.companyName.contains(trimmed, ignoreCase = true)
            matchesFilter && matchesQuery
        }

        DocumentsUiState(
            searchQuery = query,
            activeFilter = filter,
            documents = filtered,
            allDocuments = sorted,
            templates = templates,
            storeProfile = store,
            subscriptionState = sub,
            isAdmin = isAdmin
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DocumentsUiState(
            storeProfile = storeRepository.storeProfile.value,
            subscriptionState = subscriptionRepository.subscriptionState.value,
            isAdmin = authRepository.session.value?.isAdmin == true
        )
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onFilterSelected(filter: DocumentListFilter) {
        activeFilter.value = filter
    }

    fun getDocumentById(documentId: String): QuoteDocument? {
        return uiState.value.allDocuments.firstOrNull { it.id == documentId }
    }

    fun getTemplateById(templateId: String): DocumentTemplate {
        return uiState.value.templates.firstOrNull { it.id == templateId }
            ?: uiState.value.templates.first()
    }

    fun finalizeDraftDocument(documentId: String) {
        viewModelScope.launch {
            val quotaResult = subscriptionRepository.consumeDailyQuotaIfApplicable()
            if (quotaResult.isFailure) {
                _events.emit(quotaResult.exceptionOrNull()?.message ?: "محدودیت سهمیه روزانه")
                return@launch
            }
            documentRepository.updateStatus(documentId, DocumentStatus.FINALIZED)
            _events.emit("سند با موفقیت نهایی‌سازی شد.")
        }
    }

    fun markAsApproved(documentId: String) {
        viewModelScope.launch {
            documentRepository.updateStatus(documentId, DocumentStatus.APPROVED)
            _events.emit("وضعیت سند به «تأییدشده» تغییر یافت.")
        }
    }

    fun markAsSent(documentId: String) {
        viewModelScope.launch {
            documentRepository.updateStatus(documentId, DocumentStatus.SENT)
            _events.emit("وضعیت سند به «ارسال‌شده» تغییر یافت.")
        }
    }

    fun convertToOfficialInvoice(documentId: String) {
        viewModelScope.launch {
            documentRepository.convertProformaToInvoice(documentId)
            _events.emit("پیش‌فاکتور به فاکتور فروش تبدیل شد.")
        }
    }

    fun saveCustomerSignature(
        documentId: String,
        strokes: List<SignatureStroke>,
        signerName: String
    ) {
        viewModelScope.launch {
            documentRepository.updateSignature(
                documentId = documentId,
                strokes = strokes,
                signerName = signerName,
                signedAtShamsi = ShamsiDateUtils.today().toNumericString()
            )
            _events.emit("امضای مشتری روی سند ثبت شد.")
        }
    }

    fun applyTemplateToDocument(documentId: String, template: DocumentTemplate) {
        viewModelScope.launch {
            val unlocked = template.tier.isUnlockedFor(
                uiState.value.subscriptionState.activePlan,
                uiState.value.isAdmin
            )
            if (!unlocked) {
                _events.emit("قالب «${template.nameFa}» نیازمند فعال‌سازی ${template.tier.labelFa} است.")
                return@launch
            }
            documentRepository.updateTemplate(documentId, template.id)
            _events.emit("قالب «${template.nameFa}» روی سند اعمال شد.")
        }
    }

    fun deleteDocument(documentId: String) {
        viewModelScope.launch {
            documentRepository.deleteDocument(documentId)
            _events.emit("سند حذف شد.")
        }
    }

    fun requestPdfExport(document: QuoteDocument) {
        viewModelScope.launch {
            val result = pdfExportService.exportDocumentToPdf(document, uiState.value.storeProfile)
            _events.emit(
                result.exceptionOrNull()?.message
                    ?: "پنجره خروجی PDF و چاپ باز شد."
            )
        }
    }

    fun requestOnlineVerificationLink(documentId: String) {
        viewModelScope.launch {
            val result = onlineVerificationLinkService.generateVerificationLink(documentId)
            _events.emit(
                result.exceptionOrNull()?.message
                    ?: "امکان ساخت لینک تأیید آنلاین در حال حاضر فعال نیست."
            )
        }
    }

    fun generateCustomerMessageWithAi(document: QuoteDocument) {
        if (_isDraftingAiMessage.value) return
        viewModelScope.launch {
            _isDraftingAiMessage.value = true
            val result = aiQuoteService.draftCustomerCoverMessage(document, uiState.value.storeProfile)
            _isDraftingAiMessage.value = false
            result.onSuccess { msg ->
                _aiMessageResult.value = msg
            }.onFailure { err ->
                _events.emit(err.message ?: "خطا در تولید پیام با هوش مصنوعی")
            }
        }
    }

    fun clearAiMessageResult() {
        _aiMessageResult.value = null
    }
}

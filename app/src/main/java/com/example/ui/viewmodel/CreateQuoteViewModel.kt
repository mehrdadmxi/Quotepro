package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.DocumentTotals
import com.example.core.util.PriceCalculator
import com.example.core.util.ShamsiDateUtils
import com.example.data.remote.XingchiGptQuoteService
import com.example.di.QuoteProContainer
import com.example.domain.model.CatalogItem
import com.example.domain.model.Customer
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentTemplate
import com.example.domain.model.DocumentType
import com.example.domain.model.QuoteDocument
import com.example.domain.model.SignatureStroke
import com.example.domain.model.StoreProfile
import com.example.domain.model.SubscriptionState
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.CatalogRepository
import com.example.domain.repository.CustomerRepository
import com.example.domain.repository.DocumentRepository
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * وضعیت پیش‌نویس در حال ساخت در صفحه ایجاد پیش‌فاکتور.
 */
data class CreateQuoteDraft(
    val documentNumber: String,
    val type: DocumentType = DocumentType.PROFORMA,
    val selectedCustomer: Customer? = null,
    val customerNameInput: String = "",
    val customerCompanyInput: String = "",
    val customerPhoneInput: String = "",
    val customerAddressInput: String = "",
    val issueDateShamsi: ShamsiDateUtils.ShamsiDate = ShamsiDateUtils.today(),
    val validityDays: Int = 7,
    val items: List<DocumentLineItem> = emptyList(),
    val invoiceDiscountInput: String = "",
    val taxPercentInput: String = "0",
    val extraFeeInput: String = "",
    val notes: String = "",
    val selectedTemplateId: String = "tpl_formal",
    val includeLogo: Boolean = true,
    val includeStamp: Boolean = true,
    val signatureStrokes: List<SignatureStroke> = emptyList(),
    val signerName: String = ""
) {
    fun resolvedCustomer(): Customer? {
        val name = customerNameInput.trim()
        val selected = selectedCustomer
        return when {
            name.isNotBlank() -> Customer(
                id = selected?.id ?: "cust_manual",
                fullName = name,
                companyName = customerCompanyInput.trim(),
                phone = customerPhoneInput.trim(),
                nationalOrEconomicCode = selected?.nationalOrEconomicCode.orEmpty(),
                address = customerAddressInput.trim(),
                notes = selected?.notes.orEmpty()
            )
            else -> selected
        }
    }
    val invoiceDiscount: Long
        get() = ShamsiDateUtils.toEnglishDigits(invoiceDiscountInput).filter { it.isDigit() }.toLongOrNull() ?: 0L

    val taxPercent: Double
        get() = ShamsiDateUtils.toEnglishDigits(taxPercentInput).toDoubleOrNull() ?: 0.0

    val extraFee: Long
        get() = ShamsiDateUtils.toEnglishDigits(extraFeeInput).filter { it.isDigit() }.toLongOrNull() ?: 0L

    val totals: DocumentTotals
        get() = PriceCalculator.calculateDocumentTotals(
            items = items,
            invoiceDiscount = invoiceDiscount,
            taxPercent = taxPercent,
            extraFee = extraFee
        )
}

data class CreateQuoteUiState(
    val draft: CreateQuoteDraft,
    val customers: List<Customer>,
    val catalogItems: List<CatalogItem>,
    val templates: List<DocumentTemplate>,
    val storeProfile: StoreProfile,
    val subscriptionState: SubscriptionState,
    val isAdmin: Boolean = false,
    val isGeneratingAi: Boolean = false
)

sealed interface CreateQuoteEvent {
    data class ShowMessage(val message: String) : CreateQuoteEvent
    data class DocumentSaved(val documentId: String, val finalized: Boolean) : CreateQuoteEvent
}

/**
 * ViewModel ساخت پیش‌فاکتور یا فاکتور جدید با محاسبه زنده و کنترل سهمیه روزانه.
 */
class CreateQuoteViewModel(
    private val customerRepository: CustomerRepository = QuoteProContainer.customerRepository,
    private val catalogRepository: CatalogRepository = QuoteProContainer.catalogRepository,
    private val documentRepository: DocumentRepository = QuoteProContainer.documentRepository,
    private val storeRepository: StoreRepository = QuoteProContainer.storeRepository,
    private val subscriptionRepository: SubscriptionRepository = QuoteProContainer.subscriptionRepository,
    private val authRepository: AuthRepository = QuoteProContainer.authRepository,
    private val aiQuoteService: XingchiGptQuoteService = QuoteProContainer.xingchiGptQuoteService
) : ViewModel() {

    private val initialStore = storeRepository.storeProfile.value
    private val isGeneratingAi = MutableStateFlow(false)
    private val draftState = MutableStateFlow(
        CreateQuoteDraft(
            documentNumber = documentRepository.nextDocumentNumber(),
            validityDays = initialStore.defaultValidityDays,
            taxPercentInput = initialStore.defaultTaxPercent.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            },
            notes = initialStore.defaultNotes
        )
    )

    private val _events = MutableSharedFlow<CreateQuoteEvent>()
    val events: SharedFlow<CreateQuoteEvent> = _events.asSharedFlow()

    val uiState: StateFlow<CreateQuoteUiState> = combine(
        draftState,
        customerRepository.customers,
        catalogRepository.items,
        documentRepository.templates,
        combine(
            storeRepository.storeProfile,
            subscriptionRepository.subscriptionState,
            authRepository.session,
            isGeneratingAi
        ) { s, sub, sess, loading -> listOf(s, sub, sess?.isAdmin == true, loading) }
    ) { draft, customers, catalog, templates, extras ->
        val store = extras[0] as StoreProfile
        val sub = extras[1] as SubscriptionState
        val isAdmin = extras[2] as Boolean
        val loading = extras[3] as Boolean
        CreateQuoteUiState(
            draft = draft,
            customers = customers,
            catalogItems = catalog,
            templates = templates,
            storeProfile = store,
            subscriptionState = sub,
            isAdmin = isAdmin,
            isGeneratingAi = loading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CreateQuoteUiState(
            draft = draftState.value,
            customers = customerRepository.customers.value,
            catalogItems = catalogRepository.items.value,
            templates = documentRepository.templates.value,
            storeProfile = initialStore,
            subscriptionState = subscriptionRepository.subscriptionState.value,
            isAdmin = authRepository.session.value?.isAdmin == true,
            isGeneratingAi = false
        )
    )

    fun setDocumentType(type: DocumentType) {
        draftState.update { current ->
            val updatedNum = if (type == DocumentType.INVOICE) {
                current.documentNumber.replace("QP-", "INV-")
            } else {
                current.documentNumber.replace("INV-", "QP-")
            }
            current.copy(type = type, documentNumber = updatedNum)
        }
    }

    fun selectCustomer(customer: Customer) {
        draftState.update {
            it.copy(
                selectedCustomer = customer,
                customerNameInput = customer.fullName,
                customerCompanyInput = customer.companyName,
                customerPhoneInput = customer.phone,
                customerAddressInput = customer.address
            )
        }
    }

    fun updateManualCustomer(
        name: String? = null,
        company: String? = null,
        phone: String? = null,
        address: String? = null
    ) {
        draftState.update {
            it.copy(
                selectedCustomer = null,
                customerNameInput = name ?: it.customerNameInput,
                customerCompanyInput = company ?: it.customerCompanyInput,
                customerPhoneInput = phone ?: it.customerPhoneInput,
                customerAddressInput = address ?: it.customerAddressInput
            )
        }
    }

    fun setDocumentNumber(number: String) {
        draftState.update { it.copy(documentNumber = number) }
    }

    fun shiftIssueDateDays(deltaDays: Int) {
        draftState.update {
            it.copy(issueDateShamsi = ShamsiDateUtils.addDays(it.issueDateShamsi, deltaDays))
        }
    }

    fun resetIssueDateToToday() {
        draftState.update { it.copy(issueDateShamsi = ShamsiDateUtils.today()) }
    }

    fun setValidityDays(days: Int) {
        draftState.update { it.copy(validityDays = days.coerceIn(1, 365)) }
    }

    fun addCatalogItem(item: CatalogItem) {
        draftState.update { current ->
            val existingIndex = current.items.indexOfFirst { it.catalogItemId == item.id }
            val updatedItems = if (existingIndex >= 0) {
                current.items.mapIndexed { index, line ->
                    if (index == existingIndex) line.copy(quantity = line.quantity + 1.0) else line
                }
            } else {
                current.items + DocumentLineItem(
                    id = "li_${System.currentTimeMillis()}_${current.items.size}",
                    catalogItemId = item.id,
                    title = item.title,
                    unit = item.unit,
                    quantity = 1.0,
                    unitPrice = item.unitPrice,
                    lineDiscount = 0L
                )
            }
            current.copy(items = updatedItems)
        }
    }

    fun addCustomLineItem(title: String, unit: String, quantity: Double, unitPrice: Long, discount: Long) {
        if (title.isBlank() || quantity <= 0.0) return
        draftState.update { current ->
            current.copy(
                items = current.items + DocumentLineItem(
                    id = "li_${System.currentTimeMillis()}_${current.items.size}",
                    catalogItemId = null,
                    title = title.trim(),
                    unit = unit.ifBlank { "عدد" },
                    quantity = quantity,
                    unitPrice = unitPrice,
                    lineDiscount = discount.coerceAtLeast(0L)
                )
            )
        }
    }

    fun updateLineQuantity(lineId: String, newQty: Double) {
        if (newQty <= 0.0) {
            removeLineItem(lineId)
            return
        }
        draftState.update { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == lineId) it.copy(quantity = newQty) else it
                }
            )
        }
    }

    fun updateLineDetails(
        lineId: String,
        unitPrice: Long,
        lineDiscount: Long,
        title: String? = null,
        unit: String? = null
    ) {
        draftState.update { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == lineId) {
                        it.copy(
                            title = title?.trim()?.ifBlank { it.title } ?: it.title,
                            unit = unit?.trim()?.ifBlank { it.unit } ?: it.unit,
                            unitPrice = unitPrice.coerceAtLeast(0L),
                            lineDiscount = lineDiscount.coerceAtLeast(0L)
                        )
                    } else {
                        it
                    }
                }
            )
        }
    }

    fun removeLineItem(lineId: String) {
        draftState.update { current ->
            current.copy(items = current.items.filterNot { it.id == lineId })
        }
    }

    fun setInvoiceDiscountInput(value: String) {
        draftState.update { it.copy(invoiceDiscountInput = value) }
    }

    fun setTaxPercentInput(value: String) {
        draftState.update { it.copy(taxPercentInput = value) }
    }

    fun setExtraFeeInput(value: String) {
        draftState.update { it.copy(extraFeeInput = value) }
    }

    fun setNotes(value: String) {
        draftState.update { it.copy(notes = value) }
    }

    fun selectTemplate(template: DocumentTemplate) {
        val state = uiState.value
        if (!template.tier.isUnlockedFor(state.subscriptionState.activePlan, state.isAdmin)) {
            viewModelScope.launch {
                _events.emit(
                    CreateQuoteEvent.ShowMessage(
                        "قالب «${template.nameFa}» نیازمند فعال‌سازی ${template.tier.labelFa} از بخش حساب کاربری است."
                    )
                )
            }
            return
        }
        draftState.update { it.copy(selectedTemplateId = template.id) }
    }

    fun setIncludeLogo(include: Boolean) {
        draftState.update { it.copy(includeLogo = include) }
    }

    fun setIncludeStamp(include: Boolean) {
        draftState.update { it.copy(includeStamp = include) }
    }

    fun setSignature(strokes: List<SignatureStroke>, signerName: String) {
        draftState.update { it.copy(signatureStrokes = strokes, signerName = signerName) }
    }

    fun buildPreviewDocument(): QuoteDocument? {
        val draft = draftState.value
        val customer = draft.resolvedCustomer() ?: return null
        return QuoteDocument(
            id = "preview",
            documentNumber = draft.documentNumber,
            type = draft.type,
            status = DocumentStatus.DRAFT,
            customer = customer,
            issueDateShamsi = draft.issueDateShamsi,
            validityDays = draft.validityDays,
            items = draft.items,
            invoiceDiscount = draft.invoiceDiscount,
            taxPercent = draft.taxPercent,
            extraFee = draft.extraFee,
            notes = draft.notes,
            templateId = draft.selectedTemplateId,
            includeLogo = draft.includeLogo,
            includeStamp = draft.includeStamp,
            signatureStrokes = draft.signatureStrokes,
            signerName = draft.signerName,
            signedAtShamsi = if (draft.signatureStrokes.isNotEmpty()) ShamsiDateUtils.today().toNumericString() else ""
        )
    }

    fun saveDocument(finalize: Boolean) {
        val draft = draftState.value
        val customer = draft.resolvedCustomer()
        if (customer == null) {
            viewModelScope.launch {
                _events.emit(CreateQuoteEvent.ShowMessage("لطفاً نام مشتری را وارد یا از فهرست انتخاب کنید."))
            }
            return
        }
        if (draft.items.isEmpty()) {
            viewModelScope.launch {
                _events.emit(CreateQuoteEvent.ShowMessage("حداقل یک کالا یا خدمت به سند اضافه کنید."))
            }
            return
        }

        viewModelScope.launch {
            if (finalize) {
                val quotaCheck = subscriptionRepository.consumeDailyQuotaIfApplicable()
                if (quotaCheck.isFailure) {
                    _events.emit(
                        CreateQuoteEvent.ShowMessage(
                            quotaCheck.exceptionOrNull()?.message ?: "سهمیه رایگان امروز تکمیل شده است."
                        )
                    )
                    return@launch
                }
            }

            val activePlan = subscriptionRepository.subscriptionState.value.activePlan
            val isAdmin = authRepository.session.value?.isAdmin == true
            val selectedTpl = documentRepository.templates.value.firstOrNull { it.id == draft.selectedTemplateId }
            val safeTemplateId = if (selectedTpl != null && selectedTpl.tier.isUnlockedFor(activePlan, isAdmin)) {
                selectedTpl.id
            } else {
                "tpl_formal"
            }

            val newId = "doc_${System.currentTimeMillis()}"
            val doc = QuoteDocument(
                id = newId,
                documentNumber = draft.documentNumber.ifBlank { documentRepository.nextDocumentNumber() },
                type = draft.type,
                status = if (finalize) DocumentStatus.FINALIZED else DocumentStatus.DRAFT,
                customer = customer,
                issueDateShamsi = draft.issueDateShamsi,
                validityDays = draft.validityDays,
                items = draft.items,
                invoiceDiscount = draft.invoiceDiscount,
                taxPercent = draft.taxPercent,
                extraFee = draft.extraFee,
                notes = draft.notes,
                templateId = safeTemplateId,
                includeLogo = draft.includeLogo,
                includeStamp = draft.includeStamp,
                signatureStrokes = draft.signatureStrokes,
                signerName = draft.signerName,
                signedAtShamsi = if (draft.signatureStrokes.isNotEmpty()) ShamsiDateUtils.today().toNumericString() else ""
            )

            documentRepository.saveDocument(doc)
            resetDraft()
            _events.emit(CreateQuoteEvent.DocumentSaved(documentId = newId, finalized = finalize))
        }
    }

    fun resetDraft() {
        val store = storeRepository.storeProfile.value
        draftState.value = CreateQuoteDraft(
            documentNumber = documentRepository.nextDocumentNumber(),
            validityDays = store.defaultValidityDays,
            taxPercentInput = store.defaultTaxPercent.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            },
            notes = store.defaultNotes
        )
    }

    fun generateQuoteWithAi(prompt: String) {
        if (isGeneratingAi.value) return
        viewModelScope.launch {
            isGeneratingAi.value = true
            val result = aiQuoteService.generateQuoteDraftFromPrompt(
                userPrompt = prompt,
                storeName = storeRepository.storeProfile.value.storeName
            )
            isGeneratingAi.value = false
            result.onSuccess { suggestion ->
                if (suggestion.suggestedItems.isEmpty() && suggestion.suggestedNotes.isBlank()) {
                    _events.emit(CreateQuoteEvent.ShowMessage("موردی از پاسخ هوش مصنوعی استخراج نشد."))
                } else {
                    draftState.update { current ->
                        current.copy(
                            items = current.items + suggestion.suggestedItems,
                            notes = suggestion.suggestedNotes.ifBlank { current.notes }
                        )
                    }
                    _events.emit(
                        CreateQuoteEvent.ShowMessage(
                            "پیشنهاد هوشمند (${suggestion.suggestedItems.size} ردیف) به پیش‌فاکتور اضافه شد."
                        )
                    )
                }
            }.onFailure { err ->
                _events.emit(CreateQuoteEvent.ShowMessage(err.message ?: "خطا در ارتباط با سرویس هوش مصنوعی"))
            }
        }
    }
}

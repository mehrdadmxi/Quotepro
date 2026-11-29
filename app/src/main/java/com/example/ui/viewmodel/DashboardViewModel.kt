package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.ShamsiDateUtils
import com.example.di.QuoteProContainer
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentType
import com.example.domain.model.QuoteDocument
import com.example.domain.model.StoreProfile
import com.example.domain.model.SubscriptionState
import com.example.domain.repository.DocumentRepository
import com.example.domain.repository.StoreRepository
import com.example.domain.repository.SubscriptionRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * وضعیت جامع داشبورد مدیریت.
 */
data class DashboardUiState(
    val storeProfile: StoreProfile,
    val subscriptionState: SubscriptionState,
    val totalDocumentsCount: Int,
    val todayProformasCount: Int,
    val approvedDocumentsCount: Int,
    val totalDocumentsAmount: Long,
    val recentDocuments: List<QuoteDocument>,
    val todayShamsiFormatted: String
)

/**
 * ViewModel داشبورد مدیریت QuotePro.
 */
class DashboardViewModel(
    documentRepository: DocumentRepository = QuoteProContainer.documentRepository,
    storeRepository: StoreRepository = QuoteProContainer.storeRepository,
    subscriptionRepository: SubscriptionRepository = QuoteProContainer.subscriptionRepository
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(
        documentRepository.documents,
        storeRepository.storeProfile,
        subscriptionRepository.subscriptionState
    ) { documents, store, subscription ->
        val today = ShamsiDateUtils.today()
        val todayProformas = documents.count {
            it.type == DocumentType.PROFORMA && it.issueDateShamsi == today
        }
        val approvedCount = documents.count {
            it.status == DocumentStatus.APPROVED || it.status == DocumentStatus.CONVERTED
        }
        val totalAmount = documents.sumOf { it.totals.grandTotal }

        DashboardUiState(
            storeProfile = store,
            subscriptionState = subscription,
            totalDocumentsCount = documents.size,
            todayProformasCount = todayProformas,
            approvedDocumentsCount = approvedCount,
            totalDocumentsAmount = totalAmount,
            recentDocuments = documents.sortedByDescending { it.createdAtMillis }.take(5),
            todayShamsiFormatted = today.toReadableString()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(
            storeProfile = storeRepository.storeProfile.value,
            subscriptionState = subscriptionRepository.subscriptionState.value,
            totalDocumentsCount = 0,
            todayProformasCount = 0,
            approvedDocumentsCount = 0,
            totalDocumentsAmount = 0L,
            recentDocuments = emptyList(),
            todayShamsiFormatted = ShamsiDateUtils.today().toReadableString()
        )
    )
}

package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.ShamsiDateUtils
import com.example.di.QuoteProContainer
import com.example.domain.model.CatalogItem
import com.example.domain.model.CatalogItemType
import com.example.domain.repository.CatalogRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * وضعیت صفحه مدیریت کالاها و خدمات.
 */
data class CatalogUiState(
    val searchQuery: String = "",
    val selectedTypeFilter: CatalogItemType? = null,
    val items: List<CatalogItem> = emptyList(),
    val totalCount: Int = 0
)

/**
 * ViewModel مدیریت کالاها و خدمات (فیلتر، جستجو، افزودن، ویرایش و حذف).
 */
class CatalogViewModel(
    private val catalogRepository: CatalogRepository = QuoteProContainer.catalogRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val typeFilter = MutableStateFlow<CatalogItemType?>(null)

    val uiState: StateFlow<CatalogUiState> = combine(
        catalogRepository.items,
        searchQuery,
        typeFilter
    ) { list, query, filter ->
        val trimmed = query.trim()
        val filtered = list.filter { item ->
            val matchesType = filter == null || item.type == filter
            val matchesQuery = trimmed.isEmpty() ||
                item.title.contains(trimmed, ignoreCase = true) ||
                item.sku.contains(trimmed, ignoreCase = true)
            matchesType && matchesQuery
        }
        CatalogUiState(
            searchQuery = query,
            selectedTypeFilter = filter,
            items = filtered,
            totalCount = list.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CatalogUiState()
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onTypeFilterChange(filter: CatalogItemType?) {
        typeFilter.value = filter
    }

    fun saveCatalogItem(
        id: String?,
        title: String,
        sku: String,
        unit: String,
        unitPrice: Long,
        type: CatalogItemType,
        description: String
    ) {
        viewModelScope.launch {
            val item = CatalogItem(
                id = id ?: "cat_${System.currentTimeMillis()}",
                title = title.trim(),
                sku = sku.trim().uppercase(),
                unit = unit.trim().ifBlank { "عدد" },
                unitPrice = unitPrice,
                type = type,
                description = description.trim()
            )
            catalogRepository.upsertItem(item)
        }
    }

    fun deleteCatalogItem(itemId: String) {
        viewModelScope.launch {
            catalogRepository.deleteItem(itemId)
        }
    }

    fun parsePrice(rawInput: String): Long {
        val cleaned = ShamsiDateUtils.toEnglishDigits(rawInput).filter { it.isDigit() }
        return cleaned.toLongOrNull() ?: 0L
    }
}

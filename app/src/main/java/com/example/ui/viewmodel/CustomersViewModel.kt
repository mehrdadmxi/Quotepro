package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.ShamsiDateUtils
import com.example.di.QuoteProContainer
import com.example.domain.model.Customer
import com.example.domain.repository.CustomerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * وضعیت صفحه مدیریت مشتریان.
 */
data class CustomersUiState(
    val searchQuery: String = "",
    val customers: List<Customer> = emptyList(),
    val totalCount: Int = 0
)

/**
 * ViewModel مدیریت مشتریان (جستجو، افزودن، ویرایش و حذف).
 */
class CustomersViewModel(
    private val customerRepository: CustomerRepository = QuoteProContainer.customerRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")

    val uiState: StateFlow<CustomersUiState> = combine(
        customerRepository.customers,
        searchQuery
    ) { list, query ->
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            list
        } else {
            list.filter {
                it.fullName.contains(trimmed, ignoreCase = true) ||
                    it.companyName.contains(trimmed, ignoreCase = true) ||
                    it.phone.contains(trimmed, ignoreCase = true) ||
                    ShamsiDateUtils.toEnglishDigits(it.phone).contains(ShamsiDateUtils.toEnglishDigits(trimmed))
            }
        }
        CustomersUiState(
            searchQuery = query,
            customers = filtered,
            totalCount = list.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CustomersUiState()
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun saveCustomer(
        id: String?,
        fullName: String,
        companyName: String,
        phone: String,
        nationalCode: String,
        address: String,
        notes: String
    ) {
        viewModelScope.launch {
            val customer = Customer(
                id = id ?: "cust_${System.currentTimeMillis()}",
                fullName = fullName.trim(),
                companyName = companyName.trim(),
                phone = ShamsiDateUtils.toPersianDigits(phone.trim()),
                nationalOrEconomicCode = ShamsiDateUtils.toPersianDigits(nationalCode.trim()),
                address = address.trim(),
                notes = notes.trim(),
                createdAtShamsi = ShamsiDateUtils.today()
            )
            customerRepository.upsertCustomer(customer)
        }
    }

    fun deleteCustomer(customerId: String) {
        viewModelScope.launch {
            customerRepository.deleteCustomer(customerId)
        }
    }
}

package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.di.QuoteProContainer
import com.example.domain.model.StoreProfile
import com.example.domain.repository.StoreRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel مدیریت اطلاعات فروشگاه، لوگو و مهر PNG.
 */
class StoreProfileViewModel(
    private val storeRepository: StoreRepository = QuoteProContainer.storeRepository
) : ViewModel() {

    val storeProfile: StateFlow<StoreProfile> = storeRepository.storeProfile

    fun saveStoreProfile(updated: StoreProfile) {
        viewModelScope.launch {
            storeRepository.updateStoreProfile(updated)
        }
    }
}

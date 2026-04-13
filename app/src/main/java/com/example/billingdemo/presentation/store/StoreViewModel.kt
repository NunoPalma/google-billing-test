package com.example.billingdemo.presentation.store

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.billingdemo.domain.model.PurchaseResult
import com.example.billingdemo.domain.repository.BillingRepository
import com.example.billingdemo.domain.usecase.GetOwnedPurchasesUseCase
import com.example.billingdemo.domain.usecase.GetProductsUseCase
import com.example.billingdemo.domain.usecase.PurchaseProductUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StoreViewModel @Inject constructor(
    private val getProductsUseCase: GetProductsUseCase,
    private val purchaseProductUseCase: PurchaseProductUseCase,
    private val getOwnedPurchasesUseCase: GetOwnedPurchasesUseCase,
    private val repository: BillingRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StoreUiState())
    val uiState: StateFlow<StoreUiState> = _uiState

    init {
        loadProducts()
        collectPurchaseResults()
    }

    fun loadProducts() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            try {
                repository.connect()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, error = "Could not connect to billing service")
                }
                return@launch
            }

            // Replace these with your actual product IDs from Google Play Console
            val oneTimeProductIds = listOf("premium_upgrade", "remove_ads", "coin_pack_100")
            val subscriptionProductIds = listOf("monthly_subscription", "yearly_subscription")

            getProductsUseCase(oneTimeProductIds, subscriptionProductIds)
                .onSuccess { products ->
                    _uiState.update { it.copy(isLoading = false, products = products) }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(isLoading = false, error = error.message ?: "Failed to load products")
                    }
                }
        }
    }

    fun purchaseProduct(activity: Activity, productId: String) {
        viewModelScope.launch {
            purchaseProductUseCase(activity, productId)
                .onFailure { error ->
                    _uiState.update {
                        it.copy(purchaseMessage = error.message ?: "Purchase failed")
                    }
                }
        }
    }

    fun dismissMessage() {
        _uiState.update { it.copy(purchaseMessage = null) }
    }

    private fun collectPurchaseResults() {
        viewModelScope.launch {
            repository.purchaseResults.collect { result ->
                when (result) {
                    is PurchaseResult.Success -> {
                        _uiState.update { state ->
                            state.copy(
                                products = state.products.map { product ->
                                    if (product.id == result.productId) product.copy(isOwned = true)
                                    else product
                                },
                                purchaseMessage = "Purchase successful!",
                            )
                        }
                    }
                    is PurchaseResult.Cancelled -> {
                        _uiState.update { it.copy(purchaseMessage = "Purchase cancelled") }
                    }
                    is PurchaseResult.Error -> {
                        _uiState.update {
                            it.copy(purchaseMessage = "Purchase error: ${result.error.name}")
                        }
                    }
                    is PurchaseResult.Pending -> {
                        _uiState.update {
                            it.copy(purchaseMessage = "Purchase pending - will complete later")
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.disconnect()
    }
}

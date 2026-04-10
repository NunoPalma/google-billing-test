package com.example.billingdemo.presentation.store

import com.example.billingdemo.domain.model.Product

data class StoreUiState(
    val isLoading: Boolean = true,
    val products: List<Product> = emptyList(),
    val error: String? = null,
    val purchaseMessage: String? = null,
)

package com.example.billingdemo.domain.model

sealed interface PurchaseResult {
    data class Success(val productId: String) : PurchaseResult
    data object Cancelled : PurchaseResult
    data class Error(val error: BillingError) : PurchaseResult
    data object Pending : PurchaseResult
}

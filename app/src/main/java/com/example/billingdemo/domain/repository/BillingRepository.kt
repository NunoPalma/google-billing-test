package com.example.billingdemo.domain.repository

import android.app.Activity
import com.example.billingdemo.domain.model.Product
import com.example.billingdemo.domain.model.PurchaseResult
import kotlinx.coroutines.flow.Flow

interface BillingRepository {
    val purchaseResults: Flow<PurchaseResult>

    suspend fun connect()
    fun disconnect()
    suspend fun queryProducts(
        oneTimeProductIds: List<String>,
        subscriptionProductIds: List<String>,
    ): Result<List<Product>>
    suspend fun purchaseProduct(activity: Activity, productId: String): Result<Unit>
    suspend fun queryAndAcknowledgePurchases(): Result<Set<String>>
}

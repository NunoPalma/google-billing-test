package com.example.billingdemo.domain.usecase

import android.app.Activity
import com.example.billingdemo.domain.repository.BillingRepository
import javax.inject.Inject

class PurchaseProductUseCase @Inject constructor(
    private val repository: BillingRepository,
) {
    suspend operator fun invoke(activity: Activity, productId: String): Result<Unit> =
        repository.purchaseProduct(activity, productId)
}

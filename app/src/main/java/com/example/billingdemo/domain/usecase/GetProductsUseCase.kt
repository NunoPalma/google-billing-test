package com.example.billingdemo.domain.usecase

import com.example.billingdemo.domain.model.Product
import com.example.billingdemo.domain.repository.BillingRepository
import javax.inject.Inject

class GetProductsUseCase @Inject constructor(
    private val repository: BillingRepository,
) {
    suspend operator fun invoke(
        oneTimeProductIds: List<String>,
        subscriptionProductIds: List<String>,
    ): Result<List<Product>> =
        repository.queryProducts(oneTimeProductIds, subscriptionProductIds)
}

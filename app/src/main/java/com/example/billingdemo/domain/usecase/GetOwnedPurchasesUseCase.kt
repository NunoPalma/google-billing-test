package com.example.billingdemo.domain.usecase

import com.example.billingdemo.domain.repository.BillingRepository
import javax.inject.Inject

class GetOwnedPurchasesUseCase @Inject constructor(
    private val repository: BillingRepository,
) {
    suspend operator fun invoke(): Result<Set<String>> =
        repository.queryAndAcknowledgePurchases()
}

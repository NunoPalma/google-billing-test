package com.example.billingdemo.data.repository

import android.app.Activity
import com.android.billingclient.api.Purchase
import com.example.billingdemo.data.billing.BillingClientWrapper
import com.example.billingdemo.data.billing.toDomainProduct
import com.example.billingdemo.domain.model.Product
import com.example.billingdemo.domain.model.PurchaseResult
import com.example.billingdemo.domain.repository.BillingRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BillingRepositoryImpl @Inject constructor(
    private val billingClientWrapper: BillingClientWrapper,
) : BillingRepository {

    override val purchaseResults: Flow<PurchaseResult> =
        billingClientWrapper.purchaseResults

    override suspend fun connect() {
        billingClientWrapper.connect()
        billingClientWrapper.ensureConnected()
    }

    override fun disconnect() {
        billingClientWrapper.disconnect()
    }

    override suspend fun queryProducts(
        oneTimeProductIds: List<String>,
        subscriptionProductIds: List<String>,
    ): Result<List<Product>> {
        val ownedIds = queryAndAcknowledgePurchases().getOrDefault(emptySet())

        return billingClientWrapper.queryProductDetails(
            oneTimeProductIds = oneTimeProductIds,
            subscriptionProductIds = subscriptionProductIds,
        ).map { detailsList ->
            detailsList.map { details ->
                details.toDomainProduct(isOwned = details.productId in ownedIds)
            }
        }
    }

    override suspend fun purchaseProduct(activity: Activity, productId: String): Result<Unit> {
        return billingClientWrapper.launchBillingFlow(activity, productId)
    }

    override suspend fun queryAndAcknowledgePurchases(): Result<Set<String>> {
        return billingClientWrapper.queryPurchases().map { purchases ->
            val ownedProductIds = mutableSetOf<String>()
            purchases.forEach { purchase ->
                if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                    if (!purchase.isAcknowledged) {
                        billingClientWrapper.acknowledgePurchase(purchase.purchaseToken)
                    }
                    ownedProductIds.addAll(purchase.products)
                }
            }
            ownedProductIds
        }
    }
}

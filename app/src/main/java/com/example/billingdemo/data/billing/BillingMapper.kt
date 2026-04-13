package com.example.billingdemo.data.billing

import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType as SdkProductType
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import com.example.billingdemo.domain.model.BillingError
import com.example.billingdemo.domain.model.Product
import com.example.billingdemo.domain.model.ProductType

fun ProductDetails.toDomainProduct(isOwned: Boolean = false): Product {
    return when (productType) {
        SdkProductType.SUBS -> {
            val firstOffer = subscriptionOfferDetails?.firstOrNull()
            val firstPhase = firstOffer?.pricingPhases?.pricingPhaseList?.firstOrNull()
            Product(
                id = productId,
                name = name,
                description = description,
                formattedPrice = firstPhase?.formattedPrice ?: "N/A",
                type = ProductType.SUBSCRIPTION,
                billingPeriod = firstPhase?.billingPeriod,
                isOwned = isOwned,
            )
        }
        else -> Product(
            id = productId,
            name = name,
            description = description,
            formattedPrice = oneTimePurchaseOfferDetails?.formattedPrice ?: "N/A",
            type = ProductType.ONE_TIME,
            isOwned = isOwned,
        )
    }
}

fun ProductDetails.firstOfferToken(): String? =
    subscriptionOfferDetails?.firstOrNull()?.offerToken

fun BillingResult.toBillingError(): BillingError = when (responseCode) {
    BillingResponseCode.SERVICE_DISCONNECTED -> BillingError.SERVICE_DISCONNECTED
    BillingResponseCode.BILLING_UNAVAILABLE -> BillingError.BILLING_UNAVAILABLE
    BillingResponseCode.ITEM_ALREADY_OWNED -> BillingError.ITEM_ALREADY_OWNED
    BillingResponseCode.DEVELOPER_ERROR -> BillingError.DEVELOPER_ERROR
    BillingResponseCode.ERROR -> BillingError.NETWORK_ERROR
    else -> BillingError.UNKNOWN
}

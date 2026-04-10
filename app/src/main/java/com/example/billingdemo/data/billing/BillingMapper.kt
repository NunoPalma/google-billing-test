package com.example.billingdemo.data.billing

import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import com.example.billingdemo.domain.model.BillingError
import com.example.billingdemo.domain.model.Product

fun ProductDetails.toDomainProduct(isOwned: Boolean = false): Product = Product(
    id = productId,
    name = name,
    description = description,
    formattedPrice = oneTimePurchaseOfferDetails?.formattedPrice ?: "N/A",
    isOwned = isOwned,
)

fun BillingResult.toBillingError(): BillingError = when (responseCode) {
    BillingResponseCode.SERVICE_DISCONNECTED -> BillingError.SERVICE_DISCONNECTED
    BillingResponseCode.BILLING_UNAVAILABLE -> BillingError.BILLING_UNAVAILABLE
    BillingResponseCode.ITEM_ALREADY_OWNED -> BillingError.ITEM_ALREADY_OWNED
    BillingResponseCode.DEVELOPER_ERROR -> BillingError.DEVELOPER_ERROR
    BillingResponseCode.ERROR -> BillingError.NETWORK_ERROR
    else -> BillingError.UNKNOWN
}

package com.example.billingdemo.data.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.example.billingdemo.domain.model.BillingError
import com.example.billingdemo.domain.model.PurchaseResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BillingClientWrapper @Inject constructor(
    @ApplicationContext private val context: Context,
) : PurchasesUpdatedListener {

    sealed interface ConnectionState {
        data object Disconnected : ConnectionState
        data object Connecting : ConnectionState
        data object Connected : ConnectionState
        data class Error(val billingError: BillingError) : ConnectionState
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    private val _purchaseResults = MutableSharedFlow<PurchaseResult>(extraBufferCapacity = 10)
    val purchaseResults: SharedFlow<PurchaseResult> = _purchaseResults

    private val productDetailsCache = mutableMapOf<String, ProductDetails>()

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases()
        .build()

    fun connect() {
        if (_connectionState.value == ConnectionState.Connected ||
            _connectionState.value == ConnectionState.Connecting
        ) return

        _connectionState.value = ConnectionState.Connecting

        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingResponseCode.OK) {
                    _connectionState.value = ConnectionState.Connected
                } else {
                    _connectionState.value =
                        ConnectionState.Error(billingResult.toBillingError())
                }
            }

            override fun onBillingServiceDisconnected() {
                _connectionState.value = ConnectionState.Disconnected
                scope.launch { reconnectWithBackoff() }
            }
        })
    }

    fun disconnect() {
        billingClient.endConnection()
        _connectionState.value = ConnectionState.Disconnected
    }

    suspend fun ensureConnected() {
        when (_connectionState.value) {
            ConnectionState.Connected -> return
            ConnectionState.Connecting -> {
                withTimeout(10_000) {
                    _connectionState.first { it != ConnectionState.Connecting }
                }
                if (_connectionState.value != ConnectionState.Connected) {
                    throw BillingException(BillingError.SERVICE_DISCONNECTED)
                }
            }
            else -> {
                connect()
                withTimeout(10_000) {
                    _connectionState.first { it == ConnectionState.Connected }
                }
            }
        }
    }

    suspend fun queryProductDetails(
        oneTimeProductIds: List<String>,
        subscriptionProductIds: List<String>,
    ): Result<List<ProductDetails>> {
        ensureConnected()

        val combined = mutableListOf<ProductDetails>()

        if (oneTimeProductIds.isNotEmpty()) {
            queryByType(oneTimeProductIds, ProductType.INAPP)
                .onSuccess { combined.addAll(it) }
                .onFailure { return Result.failure(it) }
        }
        if (subscriptionProductIds.isNotEmpty()) {
            queryByType(subscriptionProductIds, ProductType.SUBS)
                .onSuccess { combined.addAll(it) }
                .onFailure { return Result.failure(it) }
        }

        combined.forEach { productDetailsCache[it.productId] = it }
        return Result.success(combined)
    }

    private suspend fun queryByType(
        productIds: List<String>,
        productType: String,
    ): Result<List<ProductDetails>> {
        val productList = productIds.map { id ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(productType)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        val result = billingClient.queryProductDetails(params)

        return if (result.billingResult.responseCode == BillingResponseCode.OK) {
            Result.success(result.productDetailsList.orEmpty())
        } else {
            Result.failure(BillingException(result.billingResult.toBillingError()))
        }
    }

    fun launchBillingFlow(activity: Activity, productId: String): Result<Unit> {
        val productDetails = productDetailsCache[productId]
            ?: return Result.failure(BillingException(BillingError.DEVELOPER_ERROR))

        val paramsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)

        // Subscriptions require an offer token; one-time products do not.
        if (productDetails.productType == ProductType.SUBS) {
            val offerToken = productDetails.firstOfferToken()
                ?: return Result.failure(BillingException(BillingError.DEVELOPER_ERROR))
            paramsBuilder.setOfferToken(offerToken)
        }

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(paramsBuilder.build()))
            .build()

        val result = billingClient.launchBillingFlow(activity, billingFlowParams)

        return if (result.responseCode == BillingResponseCode.OK) {
            Result.success(Unit)
        } else {
            Result.failure(BillingException(result.toBillingError()))
        }
    }

    suspend fun queryPurchases(): Result<List<Purchase>> {
        ensureConnected()

        val combined = mutableListOf<Purchase>()
        listOf(ProductType.INAPP, ProductType.SUBS).forEach { type ->
            val params = QueryPurchasesParams.newBuilder()
                .setProductType(type)
                .build()
            val result = billingClient.queryPurchasesAsync(params)
            if (result.billingResult.responseCode == BillingResponseCode.OK) {
                combined.addAll(result.purchasesList)
            } else {
                return Result.failure(BillingException(result.billingResult.toBillingError()))
            }
        }
        return Result.success(combined)
    }

    suspend fun acknowledgePurchase(purchaseToken: String): Result<Unit> {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchaseToken)
            .build()

        val result = billingClient.acknowledgePurchase(params)

        return if (result.responseCode == BillingResponseCode.OK) {
            Result.success(Unit)
        } else {
            Result.failure(BillingException(result.toBillingError()))
        }
    }

    override fun onPurchasesUpdated(
        billingResult: BillingResult,
        purchases: MutableList<Purchase>?,
    ) {
        when (billingResult.responseCode) {
            BillingResponseCode.OK -> {
                purchases?.forEach { purchase ->
                    when (purchase.purchaseState) {
                        Purchase.PurchaseState.PURCHASED -> {
                            if (!purchase.isAcknowledged) {
                                scope.launch { acknowledgePurchase(purchase.purchaseToken) }
                            }
                            purchase.products.forEach { productId ->
                                _purchaseResults.tryEmit(PurchaseResult.Success(productId))
                            }
                        }
                        Purchase.PurchaseState.PENDING -> {
                            _purchaseResults.tryEmit(PurchaseResult.Pending)
                        }
                        else -> Unit
                    }
                }
            }
            BillingResponseCode.USER_CANCELED -> {
                _purchaseResults.tryEmit(PurchaseResult.Cancelled)
            }
            else -> {
                _purchaseResults.tryEmit(
                    PurchaseResult.Error(billingResult.toBillingError())
                )
            }
        }
    }

    private suspend fun reconnectWithBackoff() {
        val delays = listOf(1000L, 2000L, 4000L)
        for (delayMs in delays) {
            delay(delayMs)
            if (_connectionState.value == ConnectionState.Connected) return
            connect()
            try {
                withTimeout(5_000) {
                    _connectionState.first {
                        it == ConnectionState.Connected || it is ConnectionState.Error
                    }
                }
                if (_connectionState.value == ConnectionState.Connected) return
            } catch (_: Exception) {
                // timeout, try next
            }
        }
        if (_connectionState.value != ConnectionState.Connected) {
            _connectionState.value = ConnectionState.Error(BillingError.SERVICE_DISCONNECTED)
        }
    }
}

class BillingException(val billingError: BillingError) : Exception(billingError.name)

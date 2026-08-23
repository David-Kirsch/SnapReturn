package com.davidkirsch.snapreturn.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of [BillingRepository]
 */
@Singleton
class BillingRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferenceManager: PreferenceManager,
    private val analyticsManager: AnalyticsManager
) : BillingRepository, PurchasesUpdatedListener {

    private val TAG = "BillingRepository"
    private lateinit var billingClient: BillingClient

    private val _isSubscribed = MutableStateFlow(preferenceManager.isSubscribed)
    override val isSubscribed: StateFlow<Boolean> = _isSubscribed.asStateFlow()

    private val _products = MutableStateFlow<List<ProductDetails>>(emptyList())
    override val products: StateFlow<List<ProductDetails>> = _products.asStateFlow()

    init {
        setupBillingClient()
    }

    private fun setupBillingClient() {
        billingClient = BillingClient.newBuilder(context)
            .setListener(this)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder()
                    .enableOneTimeProducts()
                    .build()
            )
            .enableAutoServiceReconnection()
            .build()
    }

    override fun startConnection() {
        if (billingClient.isReady) {
            queryProductDetails()
            queryPurchases()
            return
        }

        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    Log.d(TAG, "Billing Setup Finished")
                    queryProductDetails()
                    queryPurchases()
                } else {
                    Log.e(TAG, "Billing Setup Failed: ${billingResult.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                Log.w(TAG, "Billing Service Disconnected.")
                // No need to manually retry if enableAutoServiceReconnection() is used.
            }
        })
    }

    private fun queryProductDetails() {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId("snapreturn_premium_monthly")
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId("snapreturn_premium_annual_1")
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, queryProductDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val productDetailsList = queryProductDetailsResult.productDetailsList
                _products.value = productDetailsList
                Log.d(TAG, "Product details received: ${productDetailsList.size}")
                productDetailsList.forEach { product ->
                    Log.d(TAG, "Product: ${product.productId}")
                    product.subscriptionOfferDetails?.forEach { offer ->
                        Log.d(TAG, "  Offer: ${offer.offerId}, Token: ${offer.offerToken.take(10)}...")
                    }
                }

                queryProductDetailsResult.unfetchedProductList.forEach { unfetched ->
                    Log.w(TAG, "Unfetched product: ${unfetched.productId}, Reason: ${unfetched.statusCode}")
                }
            } else {
                Log.e(TAG, "Query Product Details Failed: ${billingResult.debugMessage}")
            }
        }
    }

    private fun queryPurchases() {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val hasSub = purchases.any { 
                    it.purchaseState == Purchase.PurchaseState.PURCHASED && it.isAcknowledged 
                }
                _isSubscribed.value = hasSub
                preferenceManager.isSubscribed = hasSub
                analyticsManager.setUserSubscriptionStatus(hasSub)
                Log.d(TAG, "Purchases queried. Is Subscribed: $hasSub")
            }
        }
    }

    override fun launchBillingFlow(activity: Activity, productDetails: ProductDetails) {
        analyticsManager.logTrialStarted(productDetails.productId)
        // Use BillingUtils to find the best offer token (e.g. trial if available)
        val offerToken = BillingUtils.parseSubscriptionOffer(productDetails)?.offerToken
        Log.d("BillingDebug", "Attempting purchase for ${productDetails.productId} with Token: $offerToken")
        if (offerToken == null) {
            Log.e(TAG, "No offer token found for product: ${productDetails.productId}")
            return
        }
        
        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(productDetails)
                        .setOfferToken(offerToken)
                        .build()
                )
            )
            .build()

        billingClient.launchBillingFlow(activity, billingFlowParams)
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (purchase in purchases) {
                handlePurchase(purchase)
            }
        } else if (billingResult.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) {
            analyticsManager.logBillingFlowCanceled("unknown")
            Log.d(TAG, "User canceled the purchase flow")
        } else {
            Log.e(TAG, "Purchases Updated Error: ${billingResult.debugMessage}")
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED && !purchase.isAcknowledged) {
            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient.acknowledgePurchase(params) { billingResult ->
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _isSubscribed.value = true
                    preferenceManager.isSubscribed = true
                    analyticsManager.setUserSubscriptionStatus(true)
                    analyticsManager.logEvent("subscription_purchased")
                    Log.i(TAG, "Purchase acknowledged")
                }
            }
        } else if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            _isSubscribed.value = true
            preferenceManager.isSubscribed = true
        }
    }
}

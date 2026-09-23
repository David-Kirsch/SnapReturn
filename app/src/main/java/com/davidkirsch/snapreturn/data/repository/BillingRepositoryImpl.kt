package com.davidkirsch.snapreturn.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of [BillingRepository]
 */
@Singleton
class BillingRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferenceManager: PreferenceManager,
    private val analyticsManager: AnalyticsManager,
    private val firestoreRepository: FirestoreRepository
) : BillingRepository, PurchasesUpdatedListener {

    private val TAG = "BillingRepository"
    private lateinit var billingClient: BillingClient
    private var isConnecting = false

    private val _isSubscribed = MutableStateFlow(preferenceManager.isSubscribed)
    override val isSubscribed: StateFlow<Boolean> = _isSubscribed.asStateFlow()

    private val _subscriptionTier = MutableStateFlow(preferenceManager.subscriptionTier)
    override val subscriptionTier: StateFlow<SubscriptionTier> = _subscriptionTier.asStateFlow()

    private val _subscriptionExpiration = MutableStateFlow<Long?>(null)
    override val subscriptionExpiration: StateFlow<Long?> = _subscriptionExpiration.asStateFlow()

    private val _activePurchaseToken = MutableStateFlow<String?>(null)
    override val activePurchaseToken: StateFlow<String?> = _activePurchaseToken.asStateFlow()

    private val _products = MutableStateFlow<List<ProductDetails>>(emptyList())
    override val products: StateFlow<List<ProductDetails>> = _products.asStateFlow()

    private val _tipEvent = kotlinx.coroutines.flow.MutableSharedFlow<String>()
    override val tipEvent = _tipEvent.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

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

        if (isConnecting) return

        isConnecting = true
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                isConnecting = false
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    Log.d(TAG, "Billing Setup Finished")
                    queryProductDetails()
                    queryPurchases()
                } else {
                    Log.e(TAG, "Billing Setup Failed: ${billingResult.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                isConnecting = false
                Log.w(TAG, "Billing Service Disconnected.")
            }
        })
    }

    override suspend fun refreshSubscription() {
        // 1. Refresh from Google Play
        startConnection()

        // 2. Refresh from Firestore (backup/repopulate)
        try {
            val cloudSub = firestoreRepository.getSubscription()
            if (cloudSub != null) {
                val (tier, expiration, _) = cloudSub
                
                // Only populate if current local state is FREE to avoid overriding more recent Play data
                // Or if we specifically want to "repopulate" after sign-in
                if (_subscriptionTier.value == SubscriptionTier.FREE && tier != SubscriptionTier.FREE) {
                    _isSubscribed.value = true
                    _subscriptionTier.value = tier
                    _subscriptionExpiration.value = expiration
                    
                    preferenceManager.isSubscribed = true
                    preferenceManager.subscriptionTier = tier
                    preferenceManager.lastSyncedTier = tier
                    preferenceManager.subscriptionLastSyncTime = System.currentTimeMillis()
                    
                    analyticsManager.setUserSubscriptionStatus(true)
                    analyticsManager.setUserSubscriptionTier(tier)
                    Log.d(TAG, "Subscription repopulated from Firestore: $tier")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to repopulate subscription from Firestore", e)
        }
    }

    private fun queryProductDetails() {
        val subsList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId("snapreturn_premium_monthly")
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId("snapreturn_premium_annual_1")
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId("snapreturn_pro_monthly")
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId("snapreturn_pro_annual")
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )

        val inAppList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId("tip_small")
                .setProductType(BillingClient.ProductType.INAPP)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId("tip_medium")
                .setProductType(BillingClient.ProductType.INAPP)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId("tip_large")
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )

        // Clear existing products before re-querying
        // Removed to prevent UI flickering or race conditions during rapid refreshes
        // _products.value = emptyList()

        // Query Subscriptions
        val subsParams = QueryProductDetailsParams.newBuilder().setProductList(subsList).build()
        billingClient.queryProductDetailsAsync(subsParams) { billingResult, result ->
            Log.d(TAG, "Subs Query Result: ${billingResult.responseCode}")
            processQueryResult(billingResult, result.productDetailsList)
        }

        // Query In-App Products (Tips)
        val inAppParams = QueryProductDetailsParams.newBuilder().setProductList(inAppList).build()
        billingClient.queryProductDetailsAsync(inAppParams) { billingResult, result ->
            Log.d(TAG, "In-App Query Result: ${billingResult.responseCode}")
            processQueryResult(billingResult, result.productDetailsList)
        }
    }

    private fun processQueryResult(billingResult: BillingResult, productDetailsList: List<ProductDetails>?) {
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && productDetailsList != null) {
            synchronized(this) {
                val currentList = _products.value
                // Freshly-queried entries MUST come first: distinctBy keeps the first
                // occurrence of each key, so putting currentList first (as this used to)
                // silently discarded every re-query's results in favor of whatever was
                // already cached -- meaning a price change in Play Console (or anything
                // else about a product) would never show up in this app process's
                // lifetime once that productId had been queried once, since this
                // repository is a @Singleton. That's exactly the paywall-tile-shows-
                // stale-price-but-billing-sheet-is-correct symptom: the billing sheet is
                // rendered live by the Play Store app from the product/offer id, so it
                // was never affected by this cache; only our own displayed price was.
                _products.value = (productDetailsList + currentList).distinctBy { it.productId }
            }
            
            Log.d(TAG, "Total products now: ${_products.value.size}")
            productDetailsList.forEach { product ->
                // Log the actual price Play just returned for this query, not just the
                // productId -- this is what tells us whether a "still showing old price"
                // report is a stale client-side cache (this log would already show the
                // new price) or Play itself still serving the old catalog to
                // queryProductDetailsAsync (this log shows the old price too, even
                // though the purchase sheet -- a separate, live-rendered Play Store UI --
                // may already reflect the change).
                val phaseSummary = product.subscriptionOfferDetails
                    ?.joinToString(" | ") { offer ->
                        val prices = offer.pricingPhases.pricingPhaseList
                            .joinToString(",") { it.formattedPrice }
                        "${offer.offerId ?: "base"}=[$prices]"
                    } ?: product.oneTimePurchaseOfferDetails?.formattedPrice ?: "no price info"
                Log.d(TAG, "  Loaded: ${product.productId} (${product.productType}) -> $phaseSummary")
            }
        } else {
            Log.e(TAG, "Query Product Details Failed: ${billingResult.debugMessage} (Code: ${billingResult.responseCode})")
        }
    }

    private fun queryPurchases() {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                var topTier = SubscriptionTier.FREE
                var activeToken: String? = null
                val activePurchases = purchases.filter { 
                    it.purchaseState == Purchase.PurchaseState.PURCHASED && it.isAcknowledged 
                }

                for (purchase in activePurchases) {
                    val tier = getTierForProducts(purchase.products)
                    if (tier.ordinal > topTier.ordinal) {
                        topTier = tier
                        activeToken = purchase.purchaseToken
                    }
                }

                val hasSub = topTier != SubscriptionTier.FREE
                _isSubscribed.value = hasSub
                _subscriptionTier.value = topTier
                _activePurchaseToken.value = activeToken
                preferenceManager.isSubscribed = hasSub
                preferenceManager.subscriptionTier = topTier
                analyticsManager.setUserSubscriptionStatus(hasSub)
                analyticsManager.setUserSubscriptionTier(topTier)
                Log.d(TAG, "Purchases queried. Is Subscribed: $hasSub, Tier: $topTier")
                
                // Sync with Firebase if necessary
                syncSubscriptionWithFirebase(topTier, null)
            }
        }

        // Query In-App Purchases (Tips) to consume any unconsumed tips so they can be bought again
        val inAppParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(inAppParams) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                for (purchase in purchases) {
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        Log.d(TAG, "Found unconsumed in-app purchase: ${purchase.products}, consuming now...")
                        consumeTip(purchase)
                    }
                }
            }
        }
    }

    /**
     * Synchronizes the subscription status with Firebase Firestore.
     * Throttled to once a day unless the tier has changed.
     */
    private fun syncSubscriptionWithFirebase(currentTier: SubscriptionTier, expirationDate: Long?) {
        val lastSyncedTier = preferenceManager.lastSyncedTier
        val lastSyncTime = preferenceManager.subscriptionLastSyncTime
        val currentTime = System.currentTimeMillis()
        val oneDayMillis = 24 * 60 * 60 * 1000L
        val isDailyCheckDue = (currentTime - lastSyncTime) > oneDayMillis

        val needsSync = currentTier != lastSyncedTier || (currentTier != SubscriptionTier.FREE && isDailyCheckDue)

        if (needsSync) {
            scope.launch(Dispatchers.IO) {
                try {
                    firestoreRepository.updateSubscription(currentTier, expirationDate)
                    preferenceManager.lastSyncedTier = currentTier
                    preferenceManager.subscriptionLastSyncTime = currentTime
                    Log.d(TAG, "Subscription synced with Firebase. Tier: $currentTier")
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to sync subscription with Firebase", e)
                }
            }
        }
    }

    private fun getTierForProducts(products: List<String>): SubscriptionTier {
        return when {
            products.any { it.contains("pro") } -> SubscriptionTier.PRO
            products.any { it.contains("premium") } -> SubscriptionTier.PREMIUM
            else -> SubscriptionTier.FREE
        }
    }

    override fun launchBillingFlow(activity: Activity, productDetails: ProductDetails, offerToken: String?) {
        Log.d(TAG, "launchBillingFlow called for productId=${productDetails.productId}, type=${productDetails.productType}")
        if (!billingClient.isReady) {
            Log.w(TAG, "BillingClient is not ready. Attempting reconnect...")
            startConnection()
            android.widget.Toast.makeText(activity, "Connecting to Play Store, please try again in a moment.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        val isSubscription = productDetails.productType == BillingClient.ProductType.SUBS
        
        if (isSubscription) {
            analyticsManager.logTrialStarted(productDetails.productId)
        } else {
            val bundle = android.os.Bundle().apply {
                putString("product_id", productDetails.productId)
            }
            analyticsManager.logEvent("tip_jar_clicked", bundle)
        }

        val productDetailsParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)

        if (isSubscription) {
            val isUpdate = _activePurchaseToken.value != null && _subscriptionTier.value != SubscriptionTier.FREE
            // A caller-supplied token (e.g. a promo offer from BillingUtils.findPromoOffer)
            // wins outright; otherwise fall back to the existing auto-resolution.
            val resolvedOfferToken = offerToken
                ?: BillingUtils.parseSubscriptionOffer(productDetails, ignoreTrial = isUpdate)?.offerToken
            if (resolvedOfferToken == null) {
                Log.e(TAG, "No offer token found for subscription: ${productDetails.productId}")
                return
            }
            productDetailsParamsBuilder.setOfferToken(resolvedOfferToken)
        }
        
        val billingFlowParamsBuilder = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParamsBuilder.build()))

        // Handle Upgrades/Downgrades if there's an active subscription
        val currentToken = _activePurchaseToken.value
        val currentTier = _subscriptionTier.value
        if (isSubscription && currentToken != null && currentTier != SubscriptionTier.FREE) {
            val targetTier = getTierForProducts(listOf(productDetails.productId))
            
            val prorationMode = when {
                // Upgrade: Premium -> Pro
                currentTier == SubscriptionTier.PREMIUM && targetTier == SubscriptionTier.PRO -> {
                    BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.WITH_TIME_PRORATION
                }
                // Downgrade: Pro -> Premium
                currentTier == SubscriptionTier.PRO && targetTier == SubscriptionTier.PREMIUM -> {
                    BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.DEFERRED
                }
                else -> BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.WITH_TIME_PRORATION
            }

            val updateParams = BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                .setOldPurchaseToken(currentToken)
                .setSubscriptionReplacementMode(prorationMode)
                .build()
            
            billingFlowParamsBuilder.setSubscriptionUpdateParams(updateParams)
            Log.d(TAG, "Launching billing flow with update params. Mode: $prorationMode")
        }

        val billingResult = billingClient.launchBillingFlow(activity, billingFlowParamsBuilder.build())
        Log.d(TAG, "launchBillingFlow result code: ${billingResult.responseCode}, debugMessage: ${billingResult.debugMessage}")

        if (billingResult.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED && !isSubscription) {
            Log.w(TAG, "Tip product already owned and unconsumed. Querying in-app purchases to consume...")
            queryPurchases()
            android.widget.Toast.makeText(activity, "Clearing previous tip... Please try again in a moment.", android.widget.Toast.LENGTH_SHORT).show()
        } else if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            Log.e(TAG, "Failed to launch billing flow: ${billingResult.debugMessage} (code ${billingResult.responseCode})")
        }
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
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            // Check if it's a tip (one-time product) or a subscription
            val isTip = purchase.products.any { it.startsWith("tip_") }

            if (isTip) {
                consumeTip(purchase)
            } else if (!purchase.isAcknowledged) {
                acknowledgeSubscription(purchase)
            } else {
                val tier = getTierForProducts(purchase.products)
                _isSubscribed.value = true
                _subscriptionTier.value = tier
                preferenceManager.isSubscribed = true
                preferenceManager.subscriptionTier = tier
                analyticsManager.setUserSubscriptionTier(tier)
                
                // Sync with Firebase immediately on successful purchase
                syncSubscriptionWithFirebase(tier, null)
            }
        }
    }

    private fun consumeTip(purchase: Purchase) {
        val consumeParams = ConsumeParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        
        billingClient.consumeAsync(consumeParams) { billingResult, _ ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val productId = purchase.products.firstOrNull()
                val bundle = android.os.Bundle().apply {
                    putString("product_id", productId)
                }
                analyticsManager.logEvent("tip_received", bundle)
                Log.i(TAG, "Tip consumed successfully")
                
                // Emit event to UI
                productId?.let {
                    scope.launch {
                        _tipEvent.emit(it)
                    }
                }
            }
        }
    }

    private fun acknowledgeSubscription(purchase: Purchase) {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.acknowledgePurchase(params) { billingResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val tier = getTierForProducts(purchase.products)
                _isSubscribed.value = true
                _subscriptionTier.value = tier
                preferenceManager.isSubscribed = true
                preferenceManager.subscriptionTier = tier
                analyticsManager.setUserSubscriptionStatus(true)
                analyticsManager.setUserSubscriptionTier(tier)
                analyticsManager.logEvent("subscription_purchased")
                Log.i(TAG, "Purchase acknowledged. Tier: $tier")
                
                // Sync with Firebase immediately on successful acknowledgement
                syncSubscriptionWithFirebase(tier, null)
            }
        }
    }
}

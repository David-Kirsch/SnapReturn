package com.davidkirsch.snapreturn.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import java.security.MessageDigest

/**
 * Implementation of [BillingRepository]
 */
@Singleton
class BillingRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferenceManager: PreferenceManager,
    private val analyticsManager: AnalyticsManager,
    private val firestoreRepository: FirestoreRepository,
    private val firebaseAuth: FirebaseAuth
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
        repopulateFromFirestoreIfNeeded()
    }

    /**
     * Shared by [refreshSubscription] and [restorePurchases]: pulls the last-synced tier from
     * Firestore and applies it locally, but only when local state is currently FREE -- this is
     * a cross-device catch-up (e.g. subscribed on another device, or Play hasn't reported yet
     * on this one), never allowed to downgrade what Play itself has already told this device.
     */
    private suspend fun repopulateFromFirestoreIfNeeded() {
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

    /**
     * Manual "Restore Purchases" entry point (Settings). Unlike [refreshSubscription], this
     * actually suspends until the Play re-query has completed -- not just kicked off -- so the
     * caller gets a real, immediate answer instead of racing an async callback.
     *
     * This is also the fix for a real bug: a purchase that completes on Google's side but
     * loses connectivity before this app's [acknowledgeSubscription] call finishes (e.g. the
     * user's connection drops right after tapping Subscribe) used to be invisible to this app
     * forever -- [queryPurchases] required isAcknowledged == true to count a purchase as
     * active, so an unacknowledged-but-real purchase was filtered out on every single future
     * check, even though Play Store's own "Subscriptions" screen correctly showed it as active
     * and billing the user. queryPurchases() now grants entitlement based on purchaseState
     * alone and retries acknowledgement itself whenever it finds one unacknowledged, so this
     * self-heals on the next successful network check (app launch, resume, or this button) --
     * but the button stays as a user-facing safety net for whatever edge case isn't covered.
     */
    override suspend fun restorePurchases(): Boolean {
        ensureBillingClientReady()

        val hasSub = suspendCancellableCoroutine<Boolean> { cont ->
            queryPurchases { result ->
                if (cont.isActive) cont.resume(result)
            }
        }

        queryProductDetails()

        // Deliberately NOT calling repopulateFromFirestoreIfNeeded() here. We just got a
        // fresh, direct, authoritative answer from Play for the signed-in Google account --
        // there's nothing a Firestore fallback could tell us that's more current. Calling it
        // immediately after used to race the Firestore write that queryPurchases() itself
        // kicks off (fire-and-forget, on a background coroutine): if this was the first
        // billing check since a purchase/expiration -- e.g. Firestore was never re-synced in
        // the hours since -- this read would lose that race, read back the stale pre-existing
        // Firestore value, and silently overwrite the correct fresh result with it (e.g.
        // reporting an expired subscription as "restored -- active" right after Play itself
        // said otherwise). repopulateFromFirestoreIfNeeded() still runs from
        // refreshSubscription() (app launch, sign-in) where it's needed for genuine
        // cross-account catch-up before a fresh Play answer is even available yet.

        return hasSub
    }

    /**
     * Suspends until the BillingClient connection is ready, connecting first if needed.
     * Deliberately independent of [startConnection]'s isConnecting/callback wiring (which
     * isn't suspend-friendly) -- this is only used by [restorePurchases], a rare, user-
     * triggered action, so a second connection attempt racing an in-flight one from
     * [startConnection] is an acceptable, harmless edge case.
     */
    private suspend fun ensureBillingClientReady() {
        if (billingClient.isReady) return
        suspendCancellableCoroutine<Unit> { cont ->
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onBillingServiceDisconnected() {
                    if (cont.isActive) cont.resume(Unit)
                }
            })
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

    private fun queryPurchases(onSubsResult: ((Boolean) -> Unit)? = null) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                var topTier = SubscriptionTier.FREE
                var activeToken: String? = null
                var activeOrderId: String? = null
                // Entitlement is granted the moment Play reports PURCHASED -- acknowledgement
                // is a separate "yes, I've granted this" receipt Google needs within 3 days to
                // avoid auto-refunding, not a gate on whether the purchase is real. Requiring
                // isAcknowledged here used to mean: if acknowledgeSubscription() ever failed
                // (e.g. the user's connection dropped right after buying), Play would keep
                // reporting the purchase as PURCHASED forever -- and Play Store's own
                // "Subscriptions" screen would correctly show it active and billing the user --
                // but this app would filter it out of every future queryPurchases() call too,
                // since isAcknowledged never got set. The user would be stuck paying for a
                // subscription this app insists they don't have.
                val activePurchases = purchases.filter {
                    it.purchaseState == Purchase.PurchaseState.PURCHASED
                }

                for (purchase in activePurchases) {
                    val tier = getTierForProducts(purchase.products)
                    if (tier.ordinal > topTier.ordinal) {
                        topTier = tier
                        activeToken = purchase.purchaseToken
                        activeOrderId = purchase.orderId
                    }
                    // Retry acknowledgement for anything that didn't manage it the first time
                    // (e.g. the acknowledgePurchase call itself failed due to a dropped
                    // connection). This runs every time queryPurchases() does -- app launch,
                    // every resume, and the Settings "Restore Purchases" action -- so a
                    // purchase stuck unacknowledged self-heals on the next successful network
                    // check instead of staying stuck forever.
                    if (!purchase.isAcknowledged) {
                        Log.w(TAG, "Found unacknowledged purchase for ${purchase.products}; retrying acknowledgement.")
                        acknowledgeSubscription(purchase)
                    }
                }

                val hasSub = topTier != SubscriptionTier.FREE

                if (ReviewerAccount.isCurrentUser() && !hasSub) {
                    // The reviewer account's Pro status lives only as a manual override in
                    // Firestore -- it has no real Play purchase, so Play will always
                    // (correctly, but unhelpfully here) report nothing for it. Don't let that
                    // "no purchase" result stomp the locally-cached Pro state; leave the cache
                    // exactly as-is and let repopulateFromFirestoreIfNeeded() (called right
                    // after this, from refreshSubscription()) re-apply Pro from Firestore.
                    // Applying the normal downgrade path here would flip the app's own UI to
                    // "Free" for this account on every single launch.
                    Log.d(TAG, "Reviewer account has no Play purchase (expected) -- leaving cached local subscription state as-is.")
                    onSubsResult?.invoke(_isSubscribed.value)
                } else {
                    _isSubscribed.value = hasSub
                    _subscriptionTier.value = topTier
                    _activePurchaseToken.value = activeToken
                    preferenceManager.isSubscribed = hasSub
                    preferenceManager.subscriptionTier = topTier
                    analyticsManager.setUserSubscriptionStatus(hasSub)
                    analyticsManager.setUserSubscriptionTier(topTier)
                    Log.d(TAG, "Purchases queried. Is Subscribed: $hasSub, Tier: $topTier")

                    // Sync tier/expiration/order-info with Firebase for whichever account
                    // is CURRENTLY signed in, same as tier/expiration always have -- deliberately
                    // not restricted to the account that originally bought it. The goal is being
                    // able to look up this device's active Play purchase from whatever account a
                    // user is signed into when they report an issue, anon or real, regardless of
                    // whether that's the account that made the purchase.
                    syncSubscriptionWithFirebase(topTier, null, orderId = activeOrderId, purchaseToken = activeToken)
                    onSubsResult?.invoke(hasSub)
                }
            } else {
                Log.e(TAG, "queryPurchasesAsync (SUBS) failed: ${billingResult.debugMessage}")
                onSubsResult?.invoke(_isSubscribed.value)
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
    private fun syncSubscriptionWithFirebase(
        currentTier: SubscriptionTier,
        expirationDate: Long?,
        orderId: String? = null,
        purchaseToken: String? = null
    ) {
        if (ReviewerAccount.isCurrentUser()) {
            // The reviewer account's Pro status is a manual override written directly into
            // Firestore, not a real Play purchase -- Play Billing will always (correctly, but
            // unhelpfully here) report "no active subscription" for it, since Google's
            // reviewers can't buy anything. Without this check, the very first queryPurchases()
            // after this account signs in would sync that "no purchase" result straight to
            // Firestore as FREE and silently overwrite the override.
            Log.d(TAG, "Skipping Firebase subscription sync for reviewer account.")
            return
        }

        // Anonymous sessions DO sync to Firestore -- an anon user who subscribes should
        // still get checkPricesDaily/checkWishlistPricesDaily price-check coverage. The
        // cleanup for an anon account that gets abandoned (switched away from) lives in
        // AuthRepositoryImpl's auth-state listener instead: it clears that specific uid's
        // Firestore subscription fields the moment a different account becomes current,
        // regardless of which sign-in/link/merge code path caused the switch. See that
        // listener's doc comment for why that's the more robust place for this than trying
        // to catch every abandonment point here.

        val lastSyncedTier = preferenceManager.lastSyncedTier
        val lastSyncTime = preferenceManager.subscriptionLastSyncTime
        val currentTime = System.currentTimeMillis()
        val oneDayMillis = 24 * 60 * 60 * 1000L
        val isDailyCheckDue = (currentTime - lastSyncTime) > oneDayMillis

        // A genuine purchase/acknowledgement event always carries fresh orderId/purchaseToken
        // and must never be silently dropped by the tier/daily throttle below -- that throttle
        // exists only to stop routine polling (queryPurchases, which never passes these) from
        // writing the same unchanged tier over and over.
        val needsSync = currentTier != lastSyncedTier ||
            (currentTier != SubscriptionTier.FREE && isDailyCheckDue) ||
            orderId != null ||
            purchaseToken != null

        if (needsSync) {
            scope.launch(Dispatchers.IO) {
                // Re-check right here, not just at the top of this function. This write is
                // deferred onto a background dispatcher, and FirestoreRepositoryImpl resolves
                // "which user's document" lazily via auth.currentUser at the moment it actually
                // runs -- not at the moment this coroutine was scheduled. If a different
                // account was signed in when needsSync was computed above (e.g. the anonymous
                // guest session queried Play right at app launch) and the reviewer account
                // signs in before this coroutine gets to run, this write would otherwise land
                // on the *now-current* reviewer's document instead of whichever account it was
                // actually computed for -- silently overwriting the reviewer's manually-granted
                // Pro status the moment they sign in. Bailing out here closes that race.
                if (ReviewerAccount.isCurrentUser()) {
                    Log.d(TAG, "Skipping deferred Firebase subscription sync -- reviewer account is now signed in.")
                    return@launch
                }
                try {
                    firestoreRepository.updateSubscription(currentTier, expirationDate, orderId, purchaseToken)
                    preferenceManager.lastSyncedTier = currentTier
                    preferenceManager.subscriptionLastSyncTime = currentTime
                    Log.d(TAG, "Subscription synced with Firebase. Tier: $currentTier")
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to sync subscription with Firebase", e)
                }
            }
        }
    }

    override fun clearLocalSubscriptionState() {
        // Play Billing subscriptions belong to the DEVICE's signed-in Google Play Store
        // account, not to this app's Firebase login -- so for a real paying customer, signing
        // out of the app changes nothing about what Play will report on the very next query
        // (a screen load, app resume). Force-clearing here unconditionally used to cause a
        // false "not subscribed" flash for exactly those real subscribers, right up until that
        // next query re-confirmed the same still-active purchase.
        //
        // activePurchaseToken is only non-null when the current entitlement is actually backed
        // by a live Play purchase on this device. When it's null, the entitlement came from
        // somewhere else entirely -- Firestore repopulation, e.g. the reviewer account's manual
        // override -- and nothing about signing out changes what the NEXT signed-in account
        // (an anonymous guest, here) should see. That's the only case this should clear.
        if (_activePurchaseToken.value != null) {
            Log.d(TAG, "Not clearing local subscription state on sign-out -- an active Play purchase token is present on this device.")
            return
        }

        _isSubscribed.value = false
        _subscriptionTier.value = SubscriptionTier.FREE
        _subscriptionExpiration.value = null
        Log.d(TAG, "Local subscription state cleared (sign-out) -- no Play-backed purchase was active.")
    }

    private fun getTierForProducts(products: List<String>): SubscriptionTier {
        return when {
            products.any { it.contains("pro") } -> SubscriptionTier.PRO
            products.any { it.contains("premium") } -> SubscriptionTier.PREMIUM
            else -> SubscriptionTier.FREE
        }
    }

    /**
     * SHA-256 hex digest (64 chars) of the signed-in Firebase UID, for Play Billing's
     * obfuscatedAccountId -- lets support look up which app account made a given Play
     * purchase (users can have multiple app logins on one Google Play account) without
     * sending the raw UID to Google. Returns null when signed out (anonymous/guest
     * sessions still have a Firebase UID via anonymous auth, so this is non-null in the
     * normal case; null only if auth hasn't finished initializing yet).
     */
    private fun hashedAccountIdForBilling(): String? {
        val uid = firebaseAuth.currentUser?.uid ?: return null
        return try {
            MessageDigest.getInstance("SHA-256")
                .digest(uid.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to hash Firebase UID for obfuscatedAccountId", e)
            null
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

        // Tags this purchase (new subscription, tip, or an upgrade/downgrade below) with the
        // hashed Firebase UID. There's only one BillingFlowParams.Builder for the whole flow --
        // SubscriptionUpdateParams (set further down for upgrades/downgrades) is merged into
        // this same builder rather than carrying its own obfuscatedAccountId, so setting it
        // once here covers the upgrade/downgrade path too.
        hashedAccountIdForBilling()?.let { billingFlowParamsBuilder.setObfuscatedAccountId(it) }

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
                syncSubscriptionWithFirebase(tier, null, orderId = purchase.orderId, purchaseToken = purchase.purchaseToken)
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
                syncSubscriptionWithFirebase(tier, null, orderId = purchase.orderId, purchaseToken = purchase.purchaseToken)
            }
        }
    }
}

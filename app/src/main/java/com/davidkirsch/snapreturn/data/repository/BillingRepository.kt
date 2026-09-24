package com.davidkirsch.snapreturn.data.repository

import android.app.Activity
import com.android.billingclient.api.ProductDetails
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import kotlinx.coroutines.flow.StateFlow

/**
 * BillingRepository - Handles Google Play Billing integration
 */
interface BillingRepository {
    /**
     * Observable state of the user's subscription status
     */
    val isSubscribed: StateFlow<Boolean>

    /**
     * Observable state of the user's subscription tier
     */
    val subscriptionTier: StateFlow<SubscriptionTier>

    /**
     * Observable state of the user's subscription expiration date (epoch millis)
     */
    val subscriptionExpiration: StateFlow<Long?>

    /**
     * The purchase token for the currently active subscription (needed for upgrades/downgrades)
     */
    val activePurchaseToken: StateFlow<String?>

    /**
     * List of available products (subscriptions)
     */
    val products: StateFlow<List<ProductDetails>>

    /**
     * Starts the connection to Google Play Billing
     */
    fun startConnection()

    /**
     * Refreshes the subscription status from both Google Play and Cloud Firestore
     */
    suspend fun refreshSubscription()

    /**
     * Manual "Restore Purchases" entry point (Settings). Unlike [refreshSubscription], this
     * suspends until the Google Play re-query has actually completed (not just started) --
     * retrying acknowledgement for any purchase that never managed it -- plus a Firestore
     * reconciliation, then returns whether the user has an active subscription. Use this
     * wherever the UI needs an accurate, immediate answer rather than a fire-and-forget
     * refresh; see BillingRepositoryImpl.restorePurchases for the bug this exists to recover
     * from.
     */
    suspend fun restorePurchases(): Boolean

    /**
     * Launches the billing flow for a specific product.
     *
     * @param offerToken When null (the default), the offer is auto-resolved via
     * [com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils.parseSubscriptionOffer]
     * as before (trial if eligible, otherwise the base plan). Pass a specific
     * token -- e.g. from [com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils.findPromoOffer]
     * -- to launch that exact offer instead, such as a scan-milestone promo.
     */
    fun launchBillingFlow(activity: Activity, productDetails: ProductDetails, offerToken: String? = null)

    /**
     * Flow that emits product IDs of successfully purchased tips
     */
    val tipEvent: kotlinx.coroutines.flow.SharedFlow<String>

    /**
     * Resets the in-memory subscription state ([isSubscribed], [subscriptionTier], etc.) back
     * to "no subscription" immediately -- without touching Play Billing or Firestore. Call this
     * right after signing a user out so any screen observing [isSubscribed] (e.g. Settings)
     * stops showing the just-signed-out account's Pro status right away, instead of continuing
     * to show it until the next billing query happens to run (previously only on app
     * background/resume). Clearing persisted preferences is the caller's responsibility -- this
     * only touches the live StateFlows the UI actually observes.
     */
    fun clearLocalSubscriptionState()
}

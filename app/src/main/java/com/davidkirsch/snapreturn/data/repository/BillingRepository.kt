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
}

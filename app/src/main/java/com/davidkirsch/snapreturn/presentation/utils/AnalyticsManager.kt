package com.davidkirsch.snapreturn.presentation.utils

import android.os.Bundle
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reusable helper for tracking custom funnel events and error logging.
 */
@Singleton
class AnalyticsManager @Inject constructor(
    private val firebaseAnalytics: FirebaseAnalytics,
    private val crashlytics: FirebaseCrashlytics
) {

    /**
     * Log a custom event with optional parameters.
     */
    fun logEvent(name: String, params: Bundle? = null) {
        firebaseAnalytics.logEvent(name, params)
    }

    /**
     * Track screen views.
     */
    fun logScreenView(screenName: String) {
        val bundle = Bundle().apply {
            putString(FirebaseAnalytics.Param.SCREEN_NAME, screenName)
            putString(FirebaseAnalytics.Param.SCREEN_CLASS, screenName)
        }
        logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle)
    }

    /**
     * Specifically track paywall interactions.
     */
    fun logPaywallOpened(source: String) {
        val bundle = Bundle().apply {
            putString("source", source)
        }
        logEvent("paywall_opened", bundle)
    }

    /**
     * Track which subscription option was clicked.
     */
    fun logSubscriptionOptionClicked(planType: String) {
        val bundle = Bundle().apply {
            putString("plan_type", planType)
        }
        logEvent("subscription_option_clicked", bundle)
    }

    /**
     * Track receipt scanning success/failure.
     */
    fun logReceiptScanned(success: Boolean, merchant: String? = null, method: String = "camera") {
        val bundle = Bundle().apply {
            putBoolean("success", success)
            putString("method", method)
            merchant?.let { putString("merchant", it) }
        }
        logEvent("receipt_scanned", bundle)
    }

    /**
     * Track manual receipt entry.
     */
    fun logReceiptManualAdded() {
        logEvent("receipt_manual_added")
    }

    /**
     * Track item deletion.
     */
    fun logItemDeleted() {
        logEvent("item_deleted")
    }

    /**
     * Track store policy searches.
     */
    fun logStorePolicySearched(query: String) {
        val bundle = Bundle().apply {
            putString(FirebaseAnalytics.Param.SEARCH_TERM, query)
        }
        logEvent(FirebaseAnalytics.Event.SEARCH, bundle)
    }

    /**
     * Track clicks on locked store policies.
     */
    fun logLockedPolicyTapped(storeName: String) {
        val bundle = Bundle().apply {
            putString("store_name", storeName)
        }
        logEvent("locked_policy_tapped", bundle)
    }

    /**
     * Track trial start events.
     */
    fun logTrialStarted(productId: String) {
        val bundle = Bundle().apply {
            putString("product_id", productId)
        }
        logEvent("trial_started", bundle)
    }

    /**
     * Track billing flow cancellation.
     */
    fun logBillingFlowCanceled(productId: String) {
        val bundle = Bundle().apply {
            putString("product_id", productId)
        }
        logEvent("billing_flow_canceled", bundle)
    }

    /**
     * Set user properties for filtering in Analytics.
     */
    fun setUserSubscriptionStatus(isSubscribed: Boolean) {
        firebaseAnalytics.setUserProperty("subscription_status", if (isSubscribed) "premium" else "free")
    }

    /**
     * Set user subscription tier for filtering in Analytics.
     */
    fun setUserSubscriptionTier(tier: SubscriptionTier) {
        firebaseAnalytics.setUserProperty("subscription_tier", tier.name.lowercase())
    }

    /**
     * Log non-fatal exceptions to Crashlytics.
     */
    fun logError(throwable: Throwable, message: String? = null) {
        message?.let { crashlytics.log(it) }
        crashlytics.recordException(throwable)
    }

    /**
     * Set custom user ID for both Analytics and Crashlytics.
     * Passing null resets the ID (important for anonymous/guest sessions).
     */
    fun setUserId(userId: String?) {
        firebaseAnalytics.setUserId(userId)
        // Crashlytics expects @NonNull String. Use empty string to reset.
        crashlytics.setUserId(userId ?: "")
    }
}

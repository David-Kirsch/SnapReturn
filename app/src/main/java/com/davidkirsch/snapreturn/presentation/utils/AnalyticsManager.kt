package com.davidkirsch.snapreturn.presentation.utils

import android.os.Bundle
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
     * Specifically track paywall interactions.
     */
    fun logPaywallOpened(source: String) {
        val bundle = Bundle().apply {
            putString("source", source)
        }
        logEvent("paywall_opened", bundle)
    }

    /**
     * Track receipt scanning success/failure.
     */
    fun logReceiptScanned(success: Boolean, merchant: String? = null) {
        val bundle = Bundle().apply {
            putBoolean("success", success)
            merchant?.let { putString("merchant", it) }
        }
        logEvent("receipt_scanned", bundle)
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
     * Set user properties for filtering in Analytics.
     */
    fun setUserSubscriptionStatus(isSubscribed: Boolean) {
        firebaseAnalytics.setUserProperty("subscription_status", if (isSubscribed) "premium" else "free")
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
     */
    fun setUserId(userId: String) {
        firebaseAnalytics.setUserId(userId)
        crashlytics.setUserId(userId)
    }
}

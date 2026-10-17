package com.davidkirsch.snapreturn.presentation.utils

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.provider.Settings
import com.davidkirsch.snapreturn.BuildConfig
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reusable helper for tracking custom funnel events and error logging.
 *
 * Naming: event and parameter names are snake_case, at most 40 characters, and must not
 * start with "firebase_", "google_" or "ga_". Never put user-entered text (questions,
 * item names, emails) in a parameter -- only enums, counts and booleans.
 */
@Singleton
class AnalyticsManager @Inject constructor(
    private val firebaseAnalytics: FirebaseAnalytics,
    private val crashlytics: FirebaseCrashlytics,
    private val preferenceManager: PreferenceManager,
    @ApplicationContext private val context: Context
) {

    /**
     * Log a custom event with optional parameters.
     */
    fun logEvent(name: String, params: Bundle? = null) {
        firebaseAnalytics.logEvent(name, params)
    }

    // ------------------------------------------------------------------
    // Screens
    // ------------------------------------------------------------------

    /**
     * Track screen views. Automatic screen reporting is turned off in the manifest (it only
     * ever reported "MainActivity" in this single-activity app), so this is the only source
     * of screen_view events. Use stable ids ("tab_home", "assistant_chat"), not UI labels.
     */
    fun logScreenView(screenName: String) {
        val bundle = Bundle().apply {
            putString(FirebaseAnalytics.Param.SCREEN_NAME, screenName)
            putString(FirebaseAnalytics.Param.SCREEN_CLASS, screenName)
        }
        logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle)
    }

    // ------------------------------------------------------------------
    // Onboarding
    // ------------------------------------------------------------------

    fun logOnboardingStarted(isReplay: Boolean) {
        logEvent("onboarding_started", Bundle().apply {
            putString("type", if (isReplay) "replay" else "first_run")
        })
    }

    /** [step] is 1-based so funnels read naturally (step 1 -> step 4). */
    fun logOnboardingStepViewed(step: Int, stepName: String, isReplay: Boolean) {
        logEvent("onboarding_step_viewed", Bundle().apply {
            putLong("step", step.toLong())
            putString("step_name", stepName)
            putString("type", if (isReplay) "replay" else "first_run")
        })
    }

    fun logOnboardingCompleted(calendarPermissionGranted: Boolean, isReplay: Boolean) {
        logEvent("onboarding_completed", Bundle().apply {
            putBoolean("calendar_granted", calendarPermissionGranted)
            putString("type", if (isReplay) "replay" else "first_run")
        })
    }

    // ------------------------------------------------------------------
    // Scan funnel: scan_started -> receipt_scanned -> receipt_saved
    // ------------------------------------------------------------------

    /** The document scanner or photo picker was opened. [method]: "scanner" or "gallery". */
    fun logScanStarted(method: String) {
        logEvent("scan_started", Bundle().apply { putString("method", method) })
    }

    /** The scanner/picker was closed without capturing or picking anything. */
    fun logScanCanceled(method: String) {
        logEvent("scan_canceled", Bundle().apply { putString("method", method) })
    }

    /**
     * Track receipt scanning (OCR/parsing) success/failure.
     */
    fun logReceiptScanned(success: Boolean, merchant: String? = null, method: String = "camera") {
        val bundle = Bundle().apply {
            putBoolean("success", success)
            putString("method", method)
            merchant?.let { putString("merchant", it.take(100)) }
        }
        logEvent("receipt_scanned", bundle)
    }

    /** The user backed out of the item-selection step after a successful scan. */
    fun logItemSelectionCanceled() {
        logEvent("item_selection_canceled")
    }

    /** Items picked from a scanned receipt were saved. */
    fun logReceiptSaved(itemCount: Int) {
        logEvent("receipt_saved", Bundle().apply { putLong("item_count", itemCount.toLong()) })
        logItemsAdded(itemCount, method = "scan")
    }

    fun logReceiptSaveFailed() {
        logEvent("receipt_save_failed")
    }

    /**
     * Track manual receipt entry.
     */
    fun logReceiptManualAdded() {
        logEvent("receipt_manual_added")
        logItemsAdded(1, method = "manual")
    }

    /**
     * Fires "first_item_added" exactly once per install, the first time the user saves
     * anything (scan or manual). This is the app's activation event -- mark it as a key
     * event in GA4 and import it into Google Ads as the campaign's conversion.
     */
    private fun logItemsAdded(itemCount: Int, method: String) {
        if (itemCount <= 0 || preferenceManager.firstItemAddedLogged) return
        preferenceManager.firstItemAddedLogged = true
        logEvent("first_item_added", Bundle().apply {
            putString("method", method)
            putLong("item_count", itemCount.toLong())
        })
    }

    // ------------------------------------------------------------------
    // Items
    // ------------------------------------------------------------------

    /** [source]: "list", "deep_link", "price_drop", "shared_link". */
    fun logItemDetailOpened(source: String) {
        logEvent("item_detail_opened", Bundle().apply { putString("source", source) })
    }

    fun logItemEditOpened() {
        logEvent("item_edit_opened")
    }

    fun logItemEdited() {
        logEvent("item_edited")
    }

    fun logItemMarkedReturned() {
        logEvent("item_marked_returned")
    }

    fun logItemReturnReverted() {
        logEvent("item_return_reverted")
    }

    fun logWarrantyDetailOpened() {
        logEvent("warranty_detail_opened")
    }

    fun logWarrantyLookup() {
        logEvent("warranty_lookup")
    }

    fun logItemMatchReset() {
        logEvent("item_match_reset")
    }

    /**
     * Track item deletion.
     */
    fun logItemDeleted() {
        logEvent("item_deleted")
    }

    // ------------------------------------------------------------------
    // AI assistant
    // ------------------------------------------------------------------

    fun logAssistantNoticeAccepted() {
        logEvent("assistant_notice_accepted")
    }

    /** The question text itself is never logged. */
    fun logAssistantQuestionSent(fromSuggestion: Boolean) {
        logEvent("assistant_question_sent", Bundle().apply {
            putString("source", if (fromSuggestion) "suggestion" else "typed")
        })
    }

    fun logAssistantAnswerReceived() {
        logEvent("assistant_answer_received")
    }

    /** [reason]: "daily_limit" or "error". */
    fun logAssistantError(reason: String) {
        logEvent("assistant_error", Bundle().apply { putString("reason", reason) })
    }

    /** [rating]: "up", "down" or "cleared". */
    fun logAssistantReplyRated(rating: String) {
        logEvent("assistant_reply_rated", Bundle().apply { putString("rating", rating) })
    }

    fun logAssistantReplyReported(reason: String) {
        logEvent("assistant_reply_reported", Bundle().apply { putString("reason", reason) })
    }

    fun logAssistantChatCleared() {
        logEvent("assistant_chat_cleared")
    }

    // ------------------------------------------------------------------
    // Account
    // ------------------------------------------------------------------

    /** A guest signed in to a permanent account. [method]: "google", "email" or "other". */
    fun logLogin(method: String) {
        logEvent(FirebaseAnalytics.Event.LOGIN, Bundle().apply {
            putString(FirebaseAnalytics.Param.METHOD, method)
        })
    }

    fun logSignOut() {
        logEvent("sign_out")
    }

    /**
     * User property "build_type": "debug" or "release". Lets your own test installs
     * (including every reinstall, which GA4 counts as a new user) be excluded from reports.
     */
    fun setUserBuildType(isDebug: Boolean) {
        firebaseAnalytics.setUserProperty("build_type", if (isDebug) "debug" else "release")
    }

    // ------------------------------------------------------------------
    // Internal (developer) traffic
    // ------------------------------------------------------------------

    /**
     * Short, one-way hash of this device's Android ID. On Android 8+ the Android ID is
     * fixed per device + app signing key, so it survives uninstall/reinstall (only a
     * factory reset changes it) -- unlike the Analytics app-instance ID. Debug and release
     * builds are signed differently, so they get different values. Only ever compared on
     * the device against [INTERNAL_DEVICE_IDS]; never sent anywhere.
     */
    val deviceIdHash: String by lazy {
        try {
            val androidId = readAndroidId()
            MessageDigest.getInstance("SHA-256")
                .digest(("snapreturn:$androidId").toByteArray(Charsets.UTF_8))
                .take(8)
                .joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            ""
        }
    }

    @SuppressLint("HardwareIds")
    private fun readAndroidId(): String =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()

    /** True on the developer's own devices (release builds), where analytics stays off. */
    val isInternalDevice: Boolean
        get() = !BuildConfig.DEBUG && deviceIdHash.isNotEmpty() && deviceIdHash in INTERNAL_DEVICE_IDS

    /**
     * Call first thing at startup, before logging anything. Collection is off by default
     * (manifest); this turns it on for everyone except [INTERNAL_DEVICE_IDS]. Debug builds
     * keep it on so DebugView works -- their events are tagged internal instead.
     */
    fun startCollection() {
        refreshInternalTraffic()
        firebaseAnalytics.setAnalyticsCollectionEnabled(!isInternalDevice)
        // Re-apply now that collection is on, so the user property is recorded.
        refreshInternalTraffic()
    }

    /** Whether this install was marked internal by hand (the hidden Settings toggle). */
    val isInternalDeviceEnabled: Boolean
        get() = preferenceManager.internalDevice

    fun setInternalDeviceEnabled(enabled: Boolean) {
        preferenceManager.internalDevice = enabled
        refreshInternalTraffic()
    }

    /**
     * Tags every event from the developer's own installs with traffic_type=internal, which
     * the GA4 "Internal traffic" data filter drops. Internal when: a debug build, the hidden
     * Settings toggle is on, or signed in with one of [INTERNAL_ACCOUNT_EMAILS].
     * Call at startup and whenever the signed-in account changes.
     */
    fun refreshInternalTraffic() {
        val email = try {
            FirebaseAuth.getInstance().currentUser
                ?.takeIf { !it.isAnonymous }
                ?.email
                ?.lowercase()
        } catch (e: Exception) {
            null
        }
        val reason = when {
            BuildConfig.DEBUG -> "debug_build"
            preferenceManager.internalDevice -> "device_toggle"
            email != null && email in INTERNAL_ACCOUNT_EMAILS -> "internal_account"
            else -> null
        }
        // A null value removes the default parameter again.
        firebaseAnalytics.setDefaultEventParameters(Bundle().apply {
            putString("traffic_type", if (reason != null) "internal" else null)
        })
        firebaseAnalytics.setUserProperty("internal_user", reason ?: "no")
    }

    /** User property for comparing guests with signed-in users: "guest" or "signed_in". */
    fun setUserAccountType(type: String) {
        firebaseAnalytics.setUserProperty("account_type", type)
    }

    // ------------------------------------------------------------------
    // Monetization
    // ------------------------------------------------------------------

    /**
     * Specifically track paywall interactions.
     * [source] is where it was opened from ("home", "scan", "settings", ...).
     */
    fun logPaywallOpened(source: String, tier: String) {
        val bundle = Bundle().apply {
            putString("source", source)
            putString("tier", tier)
        }
        logEvent("paywall_opened", bundle)
    }

    /** The "create an account" sheet was shown. */
    fun logRegwallShown() {
        logEvent("regwall_shown")
    }

    fun logRegwallCreateAccountClicked() {
        logEvent("regwall_create_account_clicked")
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
        firebaseAnalytics.setUserProperty("subscription_status", if (isSubscribed) "pro" else "free")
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

    private companion object {
        /** Signed in with any of these, an install's analytics are treated as internal. */
        val INTERNAL_ACCOUNT_EMAILS = setOf("davidjkirsch@gmail.com")

        /**
         * [deviceIdHash] values of the developer's own phones (release builds). Analytics is
         * never switched on for these. Get a phone's value from Settings -> App Info -> tap
         * Version 7 times (it's shown and copied to the clipboard).
         */
        val INTERNAL_DEVICE_IDS = setOf(
            "ffcc61baa4d60473", // David's phone (Play-signed builds)
            "0a466caae06a9b0f", // Pixel 4a phone
        )
    }
}

package com.davidkirsch.snapreturn.data.local

import android.content.Context
import android.content.SharedPreferences
import com.davidkirsch.snapreturn.data.model.AppConfig
import com.davidkirsch.snapreturn.data.model.CountryLocationConfig
import com.davidkirsch.snapreturn.data.model.LocationCodeManager
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.onStart
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferenceManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val sharedPreferences: SharedPreferences =
        context.getSharedPreferences("snapreturn_prefs", Context.MODE_PRIVATE)

    // Strong reference cache to prevent listeners from being garbage-collected by SharedPreferencesImpl
    private val activeListeners = java.util.concurrent.CopyOnWriteArraySet<SharedPreferences.OnSharedPreferenceChangeListener>()

    private fun registerPreferenceListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        activeListeners.add(listener)
        sharedPreferences.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun unregisterPreferenceListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener)
        activeListeners.remove(listener)
    }

    companion object {
        const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        const val KEY_REMINDERS_DAYS_BEFORE = "reminders_days_before"
        const val KEY_REMINDER_HOUR = "reminder_hour"
        const val KEY_REMINDER_MINUTE = "reminder_minute"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        const val KEY_SWIPE_HINT_SHOWN = "swipe_hint_shown"
        const val KEY_PRIORITY_HIGH_THRESHOLD = "priority_high_threshold"
        const val KEY_PRIORITY_MEDIUM_THRESHOLD = "priority_medium_threshold"
        const val KEY_IS_SUBSCRIBED = "is_subscribed"
        const val KEY_SUBSCRIPTION_TIER = "subscription_tier"
        const val KEY_LAST_SYNCED_TIER = "last_synced_tier"
        const val KEY_SUBSCRIPTION_LAST_SYNC_TIME = "subscription_last_sync_time"
        const val KEY_STORE_POLICIES_LAST_SYNC = "store_policies_last_sync"
        const val KEY_FIRST_LAUNCH_EPOCH_DAY = "first_launch_epoch_day"
        const val KEY_SCAN_COUNT = "scan_count"
        const val KEY_SCAN_MILESTONE_OFFER_LAST_SHOWN_EPOCH_DAY =
            "scan_milestone_offer_last_shown_epoch_day"
        const val KEY_SCAN_MILESTONE_OFFER_FIRST_SHOWN_EPOCH_DAY =
            "scan_milestone_offer_first_shown_epoch_day"
        const val KEY_HOLIDAY_OFFER_LAST_SHOWN_EPOCH_DAY =
            "holiday_offer_last_shown_epoch_day"
        const val KEY_PROFILE_PHOTO_URI = "profile_photo_uri"
        const val KEY_MAX_ACTIVE_ITEMS_SUBSCRIBED = "max_active_items_subscribed"
        const val KEY_MAX_ACTIVE_ITEMS_FREE = "max_active_items_free"
        const val KEY_ASSISTANT_CHAT_ENABLED = "assistant_chat_enabled"
        const val KEY_ASSISTANT_AI_NOTICE_ACCEPTED = "assistant_ai_notice_accepted"
        const val KEY_LONG_RECEIPT_TIP_SHOWN = "long_receipt_tip_shown"
        const val KEY_FIRST_ITEM_ADDED_LOGGED = "analytics_first_item_added_logged"
        const val KEY_INTERNAL_DEVICE = "analytics_internal_device"
        const val KEY_CALENDAR_SYNC_ENABLED = "calendar_sync_enabled"
        const val KEY_RATE_APP_PROMPT_SHOWN_COUNT = "rate_app_prompt_shown_count"
        const val KEY_RATE_APP_PROMPT_LAST_SHOWN_EPOCH_DAY = "rate_app_prompt_last_shown_epoch_day"
        const val KEY_RATE_APP_PROMPT_DISMISSED_FOR_GOOD = "rate_app_prompt_dismissed_for_good"
        const val KEY_USER_LOCATION_CODE = "user_location_code"
        const val KEY_USER_LANGUAGE_CODE = "user_language_code"
        const val KEY_USER_COUNTRY_ISO = "user_country_iso"
        const val KEY_USER_LOCATION_NAME = "user_location_name"
        const val KEY_USER_POSTAL_CODE = "user_postal_code"
        const val KEY_TEMP_PRICE_TRACKING_EXPIRY_MS = "temp_price_tracking_expiry_ms"
        const val KEY_TEMP_PRICE_TRACKING_ITEM_ID = "temp_price_tracking_item_id"
        const val KEY_TEMP_PRICE_TRACKING_ITEM_NAME = "temp_price_tracking_item_name"
        const val KEY_TEMP_PRICE_TRACKING_RECEIPT_ID = "temp_price_tracking_receipt_id"
    }

    val profilePhotoUriFlow: Flow<String?> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_PROFILE_PHOTO_URI) {
                trySend(prefs.getString(KEY_PROFILE_PHOTO_URI, null))
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(profilePhotoUri) }

    val remindersEnabledFlow: Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_REMINDERS_ENABLED) {
                trySend(prefs.getBoolean(KEY_REMINDERS_ENABLED, true))
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(remindersEnabled) }

    val swipeHintShownFlow: Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_SWIPE_HINT_SHOWN) {
                trySend(prefs.getBoolean(KEY_SWIPE_HINT_SHOWN, false))
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(swipeHintShown) }

    val remindersDaysBeforeFlow: Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_REMINDERS_DAYS_BEFORE) {
                trySend(prefs.getInt(KEY_REMINDERS_DAYS_BEFORE, 3))
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(remindersDaysBefore) }

    val reminderHourFlow: Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_REMINDER_HOUR) {
                trySend(prefs.getInt(KEY_REMINDER_HOUR, 9))
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(reminderHour) }

    val reminderMinuteFlow: Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_REMINDER_MINUTE) {
                trySend(prefs.getInt(KEY_REMINDER_MINUTE, 0))
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(reminderMinute) }

    val priorityHighThresholdFlow: Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_PRIORITY_HIGH_THRESHOLD) {
                trySend(prefs.getInt(KEY_PRIORITY_HIGH_THRESHOLD, 100))
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(priorityHighThreshold) }

    val priorityMediumThresholdFlow: Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_PRIORITY_MEDIUM_THRESHOLD) {
                trySend(prefs.getInt(KEY_PRIORITY_MEDIUM_THRESHOLD, 25))
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(priorityMediumThreshold) }

    var remindersEnabled: Boolean
        get() = sharedPreferences.getBoolean(KEY_REMINDERS_ENABLED, true)
        set(value) = sharedPreferences.edit().putBoolean(KEY_REMINDERS_ENABLED, value).apply()

    var remindersDaysBefore: Int
        get() = sharedPreferences.getInt(KEY_REMINDERS_DAYS_BEFORE, 3)
        set(value) = sharedPreferences.edit().putInt(KEY_REMINDERS_DAYS_BEFORE, value).apply()

    var reminderHour: Int
        get() = sharedPreferences.getInt(KEY_REMINDER_HOUR, 9)
        set(value) = sharedPreferences.edit().putInt(KEY_REMINDER_HOUR, value).apply()

    var reminderMinute: Int
        get() = sharedPreferences.getInt(KEY_REMINDER_MINUTE, 0)
        set(value) = sharedPreferences.edit().putInt(KEY_REMINDER_MINUTE, value).apply()

    var onboardingCompleted: Boolean
        get() = sharedPreferences.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        set(value) = sharedPreferences.edit().putBoolean(KEY_ONBOARDING_COMPLETED, value).apply()

    var swipeHintShown: Boolean
        get() = sharedPreferences.getBoolean(KEY_SWIPE_HINT_SHOWN, false)
        set(value) = sharedPreferences.edit().putBoolean(KEY_SWIPE_HINT_SHOWN, value).apply()

    fun resetOnboarding() {
        sharedPreferences.edit()
            .putBoolean(KEY_ONBOARDING_COMPLETED, false)
            .putBoolean(KEY_SWIPE_HINT_SHOWN, false)
            .apply()
    }

    var priorityHighThreshold: Int
        get() = sharedPreferences.getInt(KEY_PRIORITY_HIGH_THRESHOLD, 100)
        set(value) = sharedPreferences.edit().putInt(KEY_PRIORITY_HIGH_THRESHOLD, value).apply()

    var priorityMediumThreshold: Int
        get() = sharedPreferences.getInt(KEY_PRIORITY_MEDIUM_THRESHOLD, 25)
        set(value) = sharedPreferences.edit().putInt(KEY_PRIORITY_MEDIUM_THRESHOLD, value).apply()

    var isSubscribed: Boolean
        get() = sharedPreferences.getBoolean(KEY_IS_SUBSCRIBED, false)
        set(value) = sharedPreferences.edit().putBoolean(KEY_IS_SUBSCRIBED, value).apply()

    var maxActiveItemsSubscribed: Int
        get() = sharedPreferences.getInt(KEY_MAX_ACTIVE_ITEMS_SUBSCRIBED, AppConfig.DEFAULT_MAX_ACTIVE_ITEMS_SUBSCRIBED)
        set(value) = sharedPreferences.edit().putInt(KEY_MAX_ACTIVE_ITEMS_SUBSCRIBED, value).apply()

    var maxActiveItemsFree: Int
        get() = sharedPreferences.getInt(KEY_MAX_ACTIVE_ITEMS_FREE, AppConfig.DEFAULT_MAX_ACTIVE_ITEMS_FREE)
        set(value) = sharedPreferences.edit().putInt(KEY_MAX_ACTIVE_ITEMS_FREE, value).apply()

    // Set once the user dismisses the one-time "long receipt" tip shown before the first scan
    var longReceiptTipShown: Boolean
        get() = sharedPreferences.getBoolean(KEY_LONG_RECEIPT_TIP_SHOWN, false)
        set(value) = sharedPreferences.edit().putBoolean(KEY_LONG_RECEIPT_TIP_SHOWN, value).apply()

    // Analytics: set once the one-time "first_item_added" activation event has been sent
    // for this install, so it fires exactly once (used as a Google Ads conversion).
    var firstItemAddedLogged: Boolean
        get() = sharedPreferences.getBoolean(KEY_FIRST_ITEM_ADDED_LOGGED, false)
        set(value) = sharedPreferences.edit().putBoolean(KEY_FIRST_ITEM_ADDED_LOGGED, value).apply()

    // Analytics: the developer marked this install as internal (tap Version 7 times in
    // Settings), so its events are tagged traffic_type=internal and filtered out in GA4.
    var internalDevice: Boolean
        get() = sharedPreferences.getBoolean(KEY_INTERNAL_DEVICE, false)
        set(value) = sharedPreferences.edit().putBoolean(KEY_INTERNAL_DEVICE, value).apply()

    // Set once the user taps Continue on the assistant's one-time AI data notice
    var assistantAiNoticeAccepted: Boolean
        get() = sharedPreferences.getBoolean(KEY_ASSISTANT_AI_NOTICE_ACCEPTED, false)
        set(value) = sharedPreferences.edit().putBoolean(KEY_ASSISTANT_AI_NOTICE_ACCEPTED, value).apply()

    // AI assistant chat kill switch, sourced from config/app_config.json in Firebase
    // Storage (see SyncManager.fetchRemoteConfig()). Defaults to on.
    var assistantChatEnabled: Boolean
        get() = sharedPreferences.getBoolean(KEY_ASSISTANT_CHAT_ENABLED, true)
        set(value) = sharedPreferences.edit().putBoolean(KEY_ASSISTANT_CHAT_ENABLED, value).apply()

    val assistantChatEnabledFlow: Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_ASSISTANT_CHAT_ENABLED) {
                trySend(prefs.getBoolean(KEY_ASSISTANT_CHAT_ENABLED, true))
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(assistantChatEnabled) }

    // Whether the app is allowed to create/update return-deadline events on the device's
    // calendar. Independent from the OS READ_CALENDAR/WRITE_CALENDAR runtime permission --
    // this is the in-app opt-out (see Settings > Calendar Integration) so a user who has
    // granted calendar access can still turn off event creation without leaving the app.
    // Defaults to true so existing users who already have calendar sync working see no change.
    var calendarSyncEnabled: Boolean
        get() = sharedPreferences.getBoolean(KEY_CALENDAR_SYNC_ENABLED, true)
        set(value) = sharedPreferences.edit().putBoolean(KEY_CALENDAR_SYNC_ENABLED, value).apply()

    val calendarSyncEnabledFlow: Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_CALENDAR_SYNC_ENABLED) {
                trySend(prefs.getBoolean(KEY_CALENDAR_SYNC_ENABLED, true))
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(calendarSyncEnabled) }

    fun getMaxActiveItems(isSubscribed: Boolean = this.isSubscribed): Int {
        return if (isSubscribed) maxActiveItemsSubscribed else maxActiveItemsFree
    }

    val maxActiveItemsFlow: Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_MAX_ACTIVE_ITEMS_SUBSCRIBED || key == KEY_MAX_ACTIVE_ITEMS_FREE || key == KEY_IS_SUBSCRIBED) {
                trySend(getMaxActiveItems())
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(getMaxActiveItems()) }

    var subscriptionTier: SubscriptionTier
        get() = SubscriptionTier.fromName(sharedPreferences.getString(KEY_SUBSCRIPTION_TIER, null))
        set(value) = sharedPreferences.edit().putString(KEY_SUBSCRIPTION_TIER, value.name).apply()

    var lastSyncedTier: SubscriptionTier
        get() = SubscriptionTier.fromName(sharedPreferences.getString(KEY_LAST_SYNCED_TIER, null))
        set(value) = sharedPreferences.edit().putString(KEY_LAST_SYNCED_TIER, value.name).apply()

    var subscriptionLastSyncTime: Long
        get() = sharedPreferences.getLong(KEY_SUBSCRIPTION_LAST_SYNC_TIME, 0L)
        set(value) = sharedPreferences.edit().putLong(KEY_SUBSCRIPTION_LAST_SYNC_TIME, value).apply()

    var storePoliciesLastSync: Long
        get() = sharedPreferences.getLong(KEY_STORE_POLICIES_LAST_SYNC, 0L)
        set(value) = sharedPreferences.edit().putLong(KEY_STORE_POLICIES_LAST_SYNC, value).apply()

    var firstLaunchEpochDay: Long
        get() {
            var day = sharedPreferences.getLong(KEY_FIRST_LAUNCH_EPOCH_DAY, 0L)
            if (day == 0L) {
                day = java.time.LocalDate.now().toEpochDay()
                sharedPreferences.edit().putLong(KEY_FIRST_LAUNCH_EPOCH_DAY, day).apply()
            }
            return day
        }
        set(value) = sharedPreferences.edit().putLong(KEY_FIRST_LAUNCH_EPOCH_DAY, value).apply()

    // Total successful scans across the app's lifetime, used to trigger the
    // scan-milestone subscription offer (see ScanMilestoneOfferDialog) once the
    // user has proven engagement but hasn't subscribed yet.
    var scanCount: Int
        get() = sharedPreferences.getInt(KEY_SCAN_COUNT, 0)
        set(value) = sharedPreferences.edit().putInt(KEY_SCAN_COUNT, value).apply()

    fun incrementScanCount(): Int {
        val newCount = scanCount + 1
        scanCount = newCount
        return newCount
    }

    // Epoch day (java.time.LocalDate.toEpochDay) the scan-milestone offer was last
    // shown, so it surfaces at most once per calendar day. 0L means never shown.
    var scanMilestoneOfferLastShownEpochDay: Long
        get() = sharedPreferences.getLong(KEY_SCAN_MILESTONE_OFFER_LAST_SHOWN_EPOCH_DAY, 0L)
        set(value) = sharedPreferences.edit()
            .putLong(KEY_SCAN_MILESTONE_OFFER_LAST_SHOWN_EPOCH_DAY, value).apply()

    // Epoch day the scan-milestone offer was shown to this user for the very first time --
    // set once and never overwritten again. Paired with scanMilestoneOfferLastShownEpochDay's
    // once-per-day gate, this bounds the offer to a fixed window of calendar days from that
    // first appearance (see SCAN_MILESTONE_OFFER_WINDOW_DAYS in HomeScreen), after which it
    // stops showing to this user for good, even if they still qualify otherwise. 0L means the
    // offer has never been shown.
    var scanMilestoneOfferFirstShownEpochDay: Long
        get() = sharedPreferences.getLong(KEY_SCAN_MILESTONE_OFFER_FIRST_SHOWN_EPOCH_DAY, 0L)
        set(value) = sharedPreferences.edit()
            .putLong(KEY_SCAN_MILESTONE_OFFER_FIRST_SHOWN_EPOCH_DAY, value).apply()

    // Epoch day (java.time.LocalDate.toEpochDay) the Black Friday / Cyber Monday holiday offer
    // was last shown, so it surfaces at most once per calendar day. No "first shown" window is
    // needed here (unlike the scan-milestone offer) -- the calendar window itself (see
    // blackFridayWeekWindow in HomeScreen) already bounds how many days this can ever show.
    // 0L means never shown.
    var holidayOfferLastShownEpochDay: Long
        get() = sharedPreferences.getLong(KEY_HOLIDAY_OFFER_LAST_SHOWN_EPOCH_DAY, 0L)
        set(value) = sharedPreferences.edit()
            .putLong(KEY_HOLIDAY_OFFER_LAST_SHOWN_EPOCH_DAY, value).apply()

    var profilePhotoUri: String?
        get() = sharedPreferences.getString(KEY_PROFILE_PHOTO_URI, null)
        set(value) = sharedPreferences.edit().putString(KEY_PROFILE_PHOTO_URI, value).apply()

    fun clearSubscriptionData() {
        sharedPreferences.edit()
            .remove(KEY_IS_SUBSCRIBED)
            .remove(KEY_SUBSCRIPTION_TIER)
            .remove(KEY_LAST_SYNCED_TIER)
            .remove(KEY_SUBSCRIPTION_LAST_SYNC_TIME)
            .apply()
    }

    /**
     * Resets the cloud sync flags so the next billing refresh triggers a push to Firestore.
     * Useful when switching UIDs (e.g. Guest -> Permanent) to ensure the new account gets updated.
     */
    fun resetSubscriptionSyncStatus() {
        sharedPreferences.edit()
            .remove(KEY_LAST_SYNCED_TIER)
            .remove(KEY_SUBSCRIPTION_LAST_SYNC_TIME)
            .apply()
    }

    var userLocationCode: Int
        get() {
            val savedCode = sharedPreferences.getInt(KEY_USER_LOCATION_CODE, 0)
            if (savedCode != 0) return savedCode
            val defaultConfig = LocationCodeManager.getLocationForIso(LocationCodeManager.getDefaultCountryIso())
            return defaultConfig.locationCode
        }
        set(value) = sharedPreferences.edit().putInt(KEY_USER_LOCATION_CODE, value).apply()

    var userLanguageCode: String
        get() {
            val saved = sharedPreferences.getString(KEY_USER_LANGUAGE_CODE, null)
            if (!saved.isNullOrBlank()) return saved
            val defaultConfig = LocationCodeManager.getLocationForIso(LocationCodeManager.getDefaultCountryIso())
            return defaultConfig.languageCode
        }
        set(value) = sharedPreferences.edit().putString(KEY_USER_LANGUAGE_CODE, value).apply()

    var userCountryIso: String
        get() {
            val saved = sharedPreferences.getString(KEY_USER_COUNTRY_ISO, null)
            if (!saved.isNullOrBlank()) return saved
            val defaultConfig = LocationCodeManager.getLocationForIso(LocationCodeManager.getDefaultCountryIso())
            return defaultConfig.countryIsoCode
        }
        set(value) = sharedPreferences.edit().putString(KEY_USER_COUNTRY_ISO, value).apply()

    var userLocationName: String
        get() {
            val saved = sharedPreferences.getString(KEY_USER_LOCATION_NAME, null)
            if (!saved.isNullOrBlank()) return saved
            val defaultConfig = LocationCodeManager.getLocationForIso(LocationCodeManager.getDefaultCountryIso())
            return defaultConfig.locationName
        }
        set(value) = sharedPreferences.edit().putString(KEY_USER_LOCATION_NAME, value).apply()

    /**
     * Optional ZIP / postal code the user entered in Settings. The server uses it to look for
     * prices at stores near the user when a receipt has no store address (some big-box stores
     * only list their offers for a specific area). Empty when not set.
     */
    var userPostalCode: String
        get() = sharedPreferences.getString(KEY_USER_POSTAL_CODE, null).orEmpty()
        set(value) = sharedPreferences.edit().putString(KEY_USER_POSTAL_CODE, value).apply()

    val userPostalCodeFlow: Flow<String> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_USER_POSTAL_CODE) trySend(userPostalCode)
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(userPostalCode) }

    fun setLocationConfig(config: CountryLocationConfig) {
        sharedPreferences.edit()
            .putInt(KEY_USER_LOCATION_CODE, config.locationCode)
            .putString(KEY_USER_LANGUAGE_CODE, config.languageCode)
            .putString(KEY_USER_COUNTRY_ISO, config.countryIsoCode)
            .putString(KEY_USER_LOCATION_NAME, config.locationName)
            .apply()
    }

    val userCurrencyCode: String
        get() = LocationCodeManager.getLocationByCode(userLocationCode).currencyCode

    val userLocationConfig: CountryLocationConfig
        get() {
            val codeConfig = LocationCodeManager.getLocationByCode(userLocationCode)
            return CountryLocationConfig(
                locationCode = userLocationCode,
                locationName = userLocationName,
                countryIsoCode = userCountryIso,
                languageCode = userLanguageCode,
                currencyCode = codeConfig.currencyCode
            )
        }

    val userLocationConfigFlow: Flow<CountryLocationConfig> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_USER_LOCATION_CODE || key == KEY_USER_LANGUAGE_CODE || key == KEY_USER_COUNTRY_ISO || key == KEY_USER_LOCATION_NAME) {
                trySend(userLocationConfig)
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(userLocationConfig) }

    // --- Temporary 2-Day Price Drop Tracking for Free Tier ---

    var temporaryPriceTrackingExpiryMs: Long
        get() = sharedPreferences.getLong(KEY_TEMP_PRICE_TRACKING_EXPIRY_MS, 0L)
        set(value) = sharedPreferences.edit().putLong(KEY_TEMP_PRICE_TRACKING_EXPIRY_MS, value).apply()

    var temporaryPriceTrackingItemId: String?
        get() = sharedPreferences.getString(KEY_TEMP_PRICE_TRACKING_ITEM_ID, null)
        set(value) = sharedPreferences.edit().putString(KEY_TEMP_PRICE_TRACKING_ITEM_ID, value).apply()

    var temporaryPriceTrackingItemName: String?
        get() = sharedPreferences.getString(KEY_TEMP_PRICE_TRACKING_ITEM_NAME, null)
        set(value) = sharedPreferences.edit().putString(KEY_TEMP_PRICE_TRACKING_ITEM_NAME, value).apply()

    var temporaryPriceTrackingReceiptId: String?
        get() = sharedPreferences.getString(KEY_TEMP_PRICE_TRACKING_RECEIPT_ID, null)
        set(value) = sharedPreferences.edit().putString(KEY_TEMP_PRICE_TRACKING_RECEIPT_ID, value).apply()

    fun unlockTemporaryPriceTracking(
        itemId: String = "",
        itemName: String = "",
        receiptId: String = "",
        durationDays: Int = 1
    ) {
        val expiryMs = System.currentTimeMillis() + (durationDays.toLong() * 24 * 60 * 60 * 1000L)
        val editor = sharedPreferences.edit()
            .putLong(KEY_TEMP_PRICE_TRACKING_EXPIRY_MS, expiryMs)
        if (itemId.isNotBlank()) editor.putString(KEY_TEMP_PRICE_TRACKING_ITEM_ID, itemId)
        if (itemName.isNotBlank()) editor.putString(KEY_TEMP_PRICE_TRACKING_ITEM_NAME, itemName)
        if (receiptId.isNotBlank()) editor.putString(KEY_TEMP_PRICE_TRACKING_RECEIPT_ID, receiptId)
        editor.apply()
    }

    fun isTemporaryPriceTrackingActive(): Boolean {
        val expiry = temporaryPriceTrackingExpiryMs
        return expiry > System.currentTimeMillis()
    }

    fun getTemporaryPriceTrackingRemainingHours(): Int {
        val remainingMs = temporaryPriceTrackingExpiryMs - System.currentTimeMillis()
        if (remainingMs <= 0) return 0
        return ((remainingMs + (1000 * 60 * 60 - 1)) / (1000 * 60 * 60)).toInt()
    }

    val temporaryPriceTrackingActiveFlow: Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_TEMP_PRICE_TRACKING_EXPIRY_MS) {
                trySend(isTemporaryPriceTrackingActive())
            }
        }
        registerPreferenceListener(listener)
        awaitClose { unregisterPreferenceListener(listener) }
    }.onStart { emit(isTemporaryPriceTrackingActive()) }

    // --- "Enjoying the app?" rating prompt (see RateAppBottomSheet) ---
    // How many times the prompt has been shown in total, across all time -- caps the total
    // number of asks (see RATE_APP_PROMPT_MAX_SHOWN_COUNT in HomeScreen) so a user who keeps
    // dismissing it isn't nagged forever.
    var rateAppPromptShownCount: Int
        get() = sharedPreferences.getInt(KEY_RATE_APP_PROMPT_SHOWN_COUNT, 0)
        set(value) = sharedPreferences.edit().putInt(KEY_RATE_APP_PROMPT_SHOWN_COUNT, value).apply()

    fun incrementRateAppPromptShownCount(): Int {
        val newCount = rateAppPromptShownCount + 1
        rateAppPromptShownCount = newCount
        return newCount
    }

    // Epoch day (java.time.LocalDate.toEpochDay) the prompt was last shown, so repeat asks
    // are spaced out by at least RATE_APP_PROMPT_COOLDOWN_DAYS (see HomeScreen). 0L means
    // never shown.
    var rateAppPromptLastShownEpochDay: Long
        get() = sharedPreferences.getLong(KEY_RATE_APP_PROMPT_LAST_SHOWN_EPOCH_DAY, 0L)
        set(value) = sharedPreferences.edit()
            .putLong(KEY_RATE_APP_PROMPT_LAST_SHOWN_EPOCH_DAY, value).apply()

    // Set permanently once the user actually taps through to the Play Store listing, or once
    // they've dismissed the prompt RATE_APP_PROMPT_MAX_SHOWN_COUNT times -- either way, stop
    // asking this user for good.
    var rateAppPromptDismissedForGood: Boolean
        get() = sharedPreferences.getBoolean(KEY_RATE_APP_PROMPT_DISMISSED_FOR_GOOD, false)
        set(value) = sharedPreferences.edit()
            .putBoolean(KEY_RATE_APP_PROMPT_DISMISSED_FOR_GOOD, value).apply()
}

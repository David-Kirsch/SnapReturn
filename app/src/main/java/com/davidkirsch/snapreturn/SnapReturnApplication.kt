package com.davidkirsch.snapreturn

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.data.repository.SyncManager
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import com.davidkirsch.snapreturn.presentation.utils.DeadlineReminderWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application class with Hilt support.
 */
@HiltAndroidApp
class SnapReturnApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var preferenceManager: PreferenceManager

    @Inject
    lateinit var syncManager: SyncManager

    @Inject
    lateinit var analyticsManager: AnalyticsManager

    @Inject
    lateinit var billingRepository: BillingRepository

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        
        // 0. Initialize Firebase App Check
        com.google.firebase.FirebaseApp.initializeApp(this)
        val firebaseAppCheck = com.google.firebase.appcheck.FirebaseAppCheck.getInstance()
        firebaseAppCheck.installAppCheckProviderFactory(
            if (BuildConfig.DEBUG) {
                com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory.getInstance()
            } else {
                com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory.getInstance()
            }
        )

        // 1. Initialize Analytics with current state. startCollection() must come first:
        // collection is off until it decides this isn't one of the developer's devices.
        analyticsManager.startCollection()
        analyticsManager.setUserBuildType(BuildConfig.DEBUG)
        analyticsManager.setUserSubscriptionStatus(preferenceManager.isSubscribed)
        analyticsManager.setUserSubscriptionTier(preferenceManager.subscriptionTier)
        analyticsManager.logEvent("app_opened")

        // 2. Start Real-time Cloud Sync
        syncManager.startRealTimeSync()

        // 3. Initialize Billing connection to ensure background state is accurate
        billingRepository.startConnection()

        // 4. Schedule daily check for expiring return deadlines based on user preference
        DeadlineReminderWorker.scheduleDaily(
            this, 
            preferenceManager.reminderHour, 
            preferenceManager.reminderMinute
        )
    }
}

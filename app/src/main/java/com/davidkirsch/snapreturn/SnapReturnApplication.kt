package com.davidkirsch.snapreturn

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.repository.SyncManager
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

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        
        // 1. Start Real-time Cloud Sync
        syncManager.startRealTimeSync()

        // 2. Schedule daily check for expiring return deadlines based on user preference
        DeadlineReminderWorker.scheduleDaily(
            this, 
            preferenceManager.reminderHour, 
            preferenceManager.reminderMinute
        )
    }
}

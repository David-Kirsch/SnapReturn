package com.snapreturn.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.snapreturn.app.data.local.PreferenceManager
import com.snapreturn.app.presentation.utils.DeadlineReminderWorker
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

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // Schedule daily check for expiring return deadlines based on user preference
        DeadlineReminderWorker.scheduleDaily(
            this, 
            preferenceManager.reminderHour, 
            preferenceManager.reminderMinute
        )
    }
}

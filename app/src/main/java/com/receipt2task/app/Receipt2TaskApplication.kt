package com.receipt2task.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.receipt2task.app.presentation.utils.DeadlineReminderWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application class with Hilt support.
 */
@HiltAndroidApp
class Receipt2TaskApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // Schedule daily check for expiring return deadlines at 9:00 AM
        DeadlineReminderWorker.scheduleDaily(this, 8, 0)
    }
}

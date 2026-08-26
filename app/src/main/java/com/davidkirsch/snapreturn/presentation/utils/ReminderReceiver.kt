package com.davidkirsch.snapreturn.presentation.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * BroadcastReceiver that listens for:
 * 1. AlarmManager triggers to send notifications.
 * 2. Boot completion to reschedule alarms.
 */
@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {

    @Inject
    lateinit var preferenceManager: PreferenceManager

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        Log.d("ReminderReceiver", "Received broadcast: $action")

        when (action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                Log.i("ReminderReceiver", "Boot completed. Rescheduling daily reminder alarm.")
                DeadlineReminderWorker.scheduleDaily(
                    context,
                    preferenceManager.reminderHour,
                    preferenceManager.reminderMinute
                )
            }
            "com.davidkirsch.snapreturn.ACTION_SHOW_REMINDER" -> {
                Log.i("ReminderReceiver", "Alarm triggered. Enqueuing DeadlineReminderWorker.")
                
                // Enqueue a one-time work request to do the actual check/notification
                val workRequest = OneTimeWorkRequestBuilder<DeadlineReminderWorker>()
                    .addTag("alarm_triggered_worker")
                    .build()
                
                WorkManager.getInstance(context).enqueue(workRequest)

                // Reschedule for the next day
                DeadlineReminderWorker.scheduleDaily(
                    context,
                    preferenceManager.reminderHour,
                    preferenceManager.reminderMinute
                )
            }
        }
    }
}

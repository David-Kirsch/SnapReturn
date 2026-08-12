package com.receipt2task.app.presentation.utils

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.receipt2task.app.data.local.PreferenceManager
import com.receipt2task.app.data.repository.ReceiptRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

@HiltWorker
class DeadlineReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: ReceiptRepository,
    private val notificationHelper: NotificationHelper,
    private val preferenceManager: PreferenceManager
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        if (!preferenceManager.remindersEnabled) {
            android.util.Log.d("DeadlineReminderWorker", "Reminders disabled in settings. Skipping.")
            return Result.success()
        }

        val leadDays = preferenceManager.remindersDaysBefore
        val today = LocalDate.now()
        val targetDate = today.plusDays(leadDays.toLong())
        
        // Start from today, end at targetDate
        val startMs = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val endMs = targetDate.atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        android.util.Log.d("DeadlineReminderWorker", "Checking items expiring between $today and $targetDate (Lead time: $leadDays days)")

        val expiringItems = repository.getItemsExpiringBetween(startMs, endMs)
        
        android.util.Log.d("DeadlineReminderWorker", "Found ${expiringItems.size} items expiring within the window")

        if (expiringItems.isNotEmpty()) {
            val totalCount = expiringItems.size
            val dueToday = expiringItems.count { it.returnDeadlineDate == today }
            
            val finalMessage = when {
                totalCount == 1 -> {
                    val item = expiringItems.first()
                    if (item.returnDeadlineDate == today) {
                        "Today is the last day to return ${item.itemName}!"
                    } else {
                        val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, item.returnDeadlineDate)
                        "Your return window for ${item.itemName} expires in $daysLeft ${"day".pluralize(daysLeft.toInt())}!"
                    }
                }
                dueToday > 0 -> {
                    "You have $totalCount items expiring soon, including $dueToday due today!"
                }
                else -> {
                    "You have $totalCount items with return windows expiring within $leadDays days!"
                }
            }

            notificationHelper.showDeadlineReminderWithMessage(finalMessage)
        }

        return Result.success()
    }

    fun String.pluralize(count: Int) = if (count == 1) this else "${this}s"

    companion object {
        private const val WORK_NAME = "DeadlineReminderWork"

        /**
         * Enqueues a one-time execution of the worker immediately for testing.
         */
        fun runOnceNow(context: Context) {
            android.util.Log.d("DeadlineReminderWorker", "runOnceNow called")
            val workRequest = OneTimeWorkRequestBuilder<DeadlineReminderWorker>()
                .build()
            WorkManager.getInstance(context).enqueue(workRequest)
            
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(context, "Worker enqueued!", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        fun scheduleDaily(context: Context, hour: Int = 9, minute: Int = 0) {
            val currentTime = LocalDateTime.now()
            var targetTime = LocalDateTime.now()
                .withHour(hour)
                .withMinute(minute)
                .withSecond(0)
                .withNano(0)

            // If target time is in the past today, schedule for tomorrow
            if (targetTime.isBefore(currentTime)) {
                targetTime = targetTime.plusDays(1)
            }

            val initialDelay = Duration.between(currentTime, targetTime).toMinutes()

            android.util.Log.d("DeadlineReminderWorker", "Scheduling daily work at $hour:$minute. Initial delay: $initialDelay minutes")

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                .build()

            val workRequest = PeriodicWorkRequestBuilder<DeadlineReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(initialDelay, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .addTag("deadline_reminder")
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.REPLACE, // Use REPLACE to force a complete reset of the timer
                workRequest
            )
        }
    }
}

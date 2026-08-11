package com.receipt2task.app.presentation.utils

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.receipt2task.app.data.repository.ReceiptRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

@HiltWorker
class DeadlineReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: ReceiptRepository,
    private val notificationHelper: NotificationHelper
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val tomorrow = LocalDate.now().plusDays(1)
        val startMs = tomorrow.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val endMs = tomorrow.atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        android.util.Log.d("DeadlineReminderWorker", "Checking items expiring between $startMs and $endMs (Tomorrow: $tomorrow)")

        val expiringItems = repository.getItemsExpiringBetween(startMs, endMs)
        
        android.util.Log.d("DeadlineReminderWorker", "Found ${expiringItems.size} items expiring tomorrow")

        if (expiringItems.isNotEmpty()) {
            notificationHelper.showDeadlineReminder(
                itemsCount = expiringItems.size,
                firstItemName = expiringItems.firstOrNull()?.itemName
            )
        }

        return Result.success()
    }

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

        fun scheduleDaily(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                .build()

            // Run daily
            val workRequest = PeriodicWorkRequestBuilder<DeadlineReminderWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP, // Keep existing if already scheduled
                workRequest
            )
        }
    }
}

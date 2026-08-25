package com.davidkirsch.snapreturn.presentation.utils

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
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

        var expiringItems = repository.getItemsExpiringBetween(startMs, endMs)
        
        // --- Free Tier Restriction ---
        if (!preferenceManager.isSubscribed && expiringItems.isNotEmpty()) {
            val allItems = repository.getAllItems().first()
                .filter { !it.isReturned }
                .sortedBy { it.createdAt }
            
            val activeFreeItem = allItems.firstOrNull()
            expiringItems = expiringItems.filter { it.id == activeFreeItem?.id }
            android.util.Log.d("DeadlineReminderWorker", "Free tier active: filtered expiring items to 1 slot. Active ID: ${activeFreeItem?.id}")
        }
        
        android.util.Log.d("DeadlineReminderWorker", "Found ${expiringItems.size} items expiring within the window")

        if (expiringItems.isNotEmpty()) {
            val totalCount = expiringItems.size
            
            val (finalMessage, notificationId) = if (totalCount == 1) {
                val item = expiringItems.first()
                val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, item.returnDeadlineDate).toInt()
                val msg = when (daysLeft) {
                    0 -> "Today is the last day to return your ${item.itemName} to ${item.merchantName}."
                    1 -> "Tomorrow is the last day to return your ${item.itemName} to ${item.merchantName}."
                    else -> "$daysLeft days left to return your ${item.itemName} to ${item.merchantName}."
                }
                msg to (100000 + (item.id.filter { it.isDigit() }.toIntOrNull() ?: 0))
            } else {
                // Group items by days remaining
                val summaryParts = expiringItems
                    .groupBy { java.time.temporal.ChronoUnit.DAYS.between(today, it.returnDeadlineDate).toInt() }
                    .toSortedMap()
                    .map { (days, items) ->
                        val count = items.size
                        when (days) {
                            0 -> "Your return window for $count ${"item".pluralize(count)} expires today"
                            1 -> "Your return window for $count ${"item".pluralize(count)} expires tomorrow"
                            else -> "Your return window for $count ${"item".pluralize(count)} expires in $days days"
                        }
                    }
                
                // Join parts (e.g., "1 item due today, 2 items due in 3 days")
                val msg = summaryParts.joinToString(", ").replaceFirstChar { it.uppercase() } + "!"
                msg to 100001
            }

            notificationHelper.showDeadlineReminderWithMessage(finalMessage, notificationId = notificationId)
        }

        // --- Warranty Expiry Reminders (Step 5) ---
        val warrantyLeadDays = 30L
        val warrantyTargetDate = today.plusDays(warrantyLeadDays)
        val warrantyStartMs = warrantyTargetDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val warrantyEndMs = warrantyTargetDate.atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        
        var warrantyExpiringItems = repository.getItemsWithWarrantyExpiringBetween(warrantyStartMs, warrantyEndMs)
        
        // --- Free Tier Restriction ---
        if (!preferenceManager.isSubscribed && warrantyExpiringItems.isNotEmpty()) {
            val allItems = repository.getAllItems().first()
                .filter { !it.isReturned }
                .sortedBy { it.createdAt }
            
            val activeFreeItem = allItems.firstOrNull()
            warrantyExpiringItems = warrantyExpiringItems.filter { it.id == activeFreeItem?.id }
            android.util.Log.d("DeadlineReminderWorker", "Free tier active: filtered warranty items to 1 slot. Active ID: ${activeFreeItem?.id}")
        }

        if (warrantyExpiringItems.isNotEmpty()) {
            val (warrantyMessage, notificationId) = if (warrantyExpiringItems.size == 1) {
                val item = warrantyExpiringItems.first()
                "Your ${item.itemName} warranty expires in 30 days. Test them now for any defects before coverage ends." to (200000 + (item.id.filter { it.isDigit() }.toIntOrNull() ?: 0))
            } else {
                "You have ${warrantyExpiringItems.size} warranties expiring in 30 days. Check your items for any defects now." to 200001
            }
            notificationHelper.showDeadlineReminderWithMessage(warrantyMessage, "Warranty Deadline Approaching", notificationId = notificationId)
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

        fun scheduleDaily(context: Context, hour: Int = 9, minute: Int = 0, forceReplace: Boolean = false) {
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
                if (forceReplace) ExistingPeriodicWorkPolicy.REPLACE else ExistingPeriodicWorkPolicy.KEEP, 
                workRequest
            )
        }
    }
}

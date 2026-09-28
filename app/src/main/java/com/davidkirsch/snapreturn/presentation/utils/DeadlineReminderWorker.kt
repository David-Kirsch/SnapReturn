package com.davidkirsch.snapreturn.presentation.utils

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Calendar

@HiltWorker
class DeadlineReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: ReceiptRepository,
    private val notificationHelper: NotificationHelper,
    private val preferenceManager: PreferenceManager,
    private val billingRepository: BillingRepository
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        android.util.Log.d("DeadlineReminderWorker", "--- WORKER STARTED (isSubscribed: ${preferenceManager.isSubscribed}) ---")
        
        // Give billing connection a moment to finish its initial query if the app just started
        withTimeoutOrNull(3000) {
            billingRepository.isSubscribed.first { it }
        }
        android.util.Log.d("DeadlineReminderWorker", "Check after billing wait: isSubscribed=${preferenceManager.isSubscribed}")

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
            val maxFreeSlots = preferenceManager.maxActiveItemsFree
            val allItems = repository.getAllItems().first()
                .filter { !it.isReturned }
                .sortedBy { it.createdAt }
            
            val activeFreeItemIds = allItems.take(maxFreeSlots).map { it.id }.toSet()
            expiringItems = expiringItems.filter { activeFreeItemIds.contains(it.id) }
            android.util.Log.d("DeadlineReminderWorker", "Free tier active: filtered expiring items to $maxFreeSlots slots.")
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
        // Window (today -> today+30), not a single exact day: this worker only runs
        // once daily, and a single-exact-day check has no way to recover if that one
        // day's run is skipped (Doze, phone off overnight, exact-alarm permission
        // missing so it falls back to an inexact/delayed alarm) -- it would just never
        // fire for that item, ever. The return-deadline check above already uses a
        // window for the same reason. warrantyReminderSent (persisted per item) is
        // what keeps this from re-sending every day once it's gone out once.
        val warrantyLeadDays = 30L
        val warrantyTargetDate = today.plusDays(warrantyLeadDays)
        val warrantyStartMs = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val warrantyEndMs = warrantyTargetDate.atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        
        var warrantyExpiringItems = repository.getItemsWithWarrantyExpiringBetween(warrantyStartMs, warrantyEndMs)
        
        // --- Free Tier Restriction ---
        if (!preferenceManager.isSubscribed && warrantyExpiringItems.isNotEmpty()) {
            val maxFreeSlots = preferenceManager.maxActiveItemsFree
            val allItems = repository.getAllItems().first()
                .filter { !it.isReturned }
                .sortedBy { it.createdAt }
            
            val activeFreeItemIds = allItems.take(maxFreeSlots).map { it.id }.toSet()
            warrantyExpiringItems = warrantyExpiringItems.filter { activeFreeItemIds.contains(it.id) }
            android.util.Log.d("DeadlineReminderWorker", "Free tier active: filtered warranty items to $maxFreeSlots slots.")
        }

        if (warrantyExpiringItems.isNotEmpty()) {
            val (warrantyMessage, notificationId) = if (warrantyExpiringItems.size == 1) {
                val item = warrantyExpiringItems.first()
                val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, item.warrantyExpiryDate).toInt()
                val msg = when (daysLeft) {
                    0 -> "Today is the last day of your ${item.itemName} warranty. Test it now for any defects before coverage ends."
                    1 -> "Your ${item.itemName} warranty expires tomorrow. Test it now for any defects before coverage ends."
                    else -> "Your ${item.itemName} warranty expires in $daysLeft days. Test it now for any defects before coverage ends."
                }
                msg to (200000 + (item.id.filter { it.isDigit() }.toIntOrNull() ?: 0))
            } else {
                "You have ${warrantyExpiringItems.size} warranties expiring within 30 days. Check your items for any defects now." to 200001
            }
            notificationHelper.showDeadlineReminderWithMessage(warrantyMessage, "Warranty Deadline Approaching", notificationId = notificationId)
            repository.markWarrantyReminderSent(warrantyExpiringItems.map { it.id })
        }

        return Result.success()
    }

    fun String.pluralize(count: Int) = if (count == 1) this else "${this}s"

    companion object {
        private const val ACTION_SHOW_REMINDER = "com.davidkirsch.snapreturn.ACTION_SHOW_REMINDER"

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

        fun runInTenSeconds(context: Context) {
            android.util.Log.d("DeadlineReminderWorker", "runInTenSeconds scheduled")
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                action = ACTION_SHOW_REMINDER
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context, 999, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            
            val triggerTime = System.currentTimeMillis() + 10000
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                android.util.Log.w("DeadlineReminderWorker", "Exact alarm permission not granted. Falling back to non-exact.")
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }
            
            android.widget.Toast.makeText(context, "Closing app in 3s... wait for it!", android.widget.Toast.LENGTH_SHORT).show()
        }

        fun scheduleDaily(context: Context, hour: Int = 9, minute: Int = 0) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                action = ACTION_SHOW_REMINDER
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context, 100, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val calendar = Calendar.getInstance().apply {
                timeInMillis = System.currentTimeMillis()
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                
                // If the time has already passed today, schedule for tomorrow
                if (timeInMillis <= System.currentTimeMillis()) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }

            android.util.Log.d("DeadlineReminderWorker", "Scheduling daily alarm via AlarmManager at $hour:$minute. Target: ${calendar.time}")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                android.util.Log.w("DeadlineReminderWorker", "Exact alarm permission not granted. Falling back to non-exact.")
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            }
        }
    }
}

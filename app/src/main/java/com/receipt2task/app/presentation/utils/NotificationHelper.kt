package com.receipt2task.app.presentation.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.receipt2task.app.MainActivity
import com.receipt2task.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        const val CHANNEL_ID = "return_deadline_reminders"
        const val NOTIFICATION_ID = 1001
    }

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Return Reminders"
            val descriptionText = "Notifications for upcoming return deadlines"
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showDeadlineReminder(itemsCount: Int, firstItemName: String?) {
        android.util.Log.d("NotificationHelper", "Preparing notification for $itemsCount items. First item: $firstItemName")
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent: PendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_IMMUTABLE
        )

        val title = "Return Deadline Approaching"
        val message = if (itemsCount == 1) {
            "Your return window for $firstItemName expires tomorrow!"
        } else {
            "You have $itemsCount items with return windows expiring tomorrow!"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.outline)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        with(NotificationManagerCompat.from(context)) {
            // Check for permission is required on Android 13+
            // WorkManager will handle the execution, but we should be mindful
            try {
                android.util.Log.d("NotificationHelper", "Sending notification...")
                notify(NOTIFICATION_ID, builder.build())
                android.util.Log.d("NotificationHelper", "Notification sent successfully.")
            } catch (e: SecurityException) {
                android.util.Log.e("NotificationHelper", "SecurityException: Missing POST_NOTIFICATIONS permission", e)
            }
        }
    }
}

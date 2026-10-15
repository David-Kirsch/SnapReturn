package com.davidkirsch.snapreturn.presentation.utils

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.davidkirsch.snapreturn.MainActivity
import com.davidkirsch.snapreturn.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        const val CHANNEL_ID_RETURN_REMINDERS = "snapreturn_return_reminders_v1"
        const val CHANNEL_ID_PRICE_ALERTS = "snapreturn_price_alerts_v1"
        // General announcements sent from Firebase Console campaigns (holiday tips etc.),
        // kept separate so users can mute these without losing price/return alerts.
        // Also the manifest's default_notification_channel_id.
        const val CHANNEL_ID_UPDATES = "snapreturn_updates_v2"
        // v1 was created with IMPORTANCE_DEFAULT (no heads-up). Channel importance can't be
        // raised after creation, so v1 is deleted and replaced by v2 at IMPORTANCE_HIGH.
        private const val LEGACY_CHANNEL_ID_UPDATES_V1 = "snapreturn_updates_v1"
        // The old human support chat's channel. No longer used; deleted on startup so it
        // doesn't linger in the app's notification settings.
        private const val LEGACY_CHANNEL_ID_SUPPORT = "snapreturn_support_v1"
        const val NOTIFICATION_ID = 1001
    }

    init {
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // 1. Create a custom Notification Channel Group
            val groupId = "snapreturn_main_group"
            val groupName = "SnapReturn Alerts"
            val channelGroup = NotificationChannelGroup(groupId, groupName)
            notificationManager.createNotificationChannelGroup(channelGroup)

            // 2. Create Return Reminders Channel and assign it to the group
            val returnChannel = NotificationChannel(
                CHANNEL_ID_RETURN_REMINDERS,
                "Return Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for upcoming return deadlines"
                group = groupId // 👈 Assign to group
            }
            notificationManager.createNotificationChannel(returnChannel)

            // 3. Create Price Alerts Channel and assign it to the group
            val priceChannel = NotificationChannel(
                CHANNEL_ID_PRICE_ALERTS,
                "Price Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications when tracked items drop in price"
                group = groupId // 👈 Assign to group
            }
            notificationManager.createNotificationChannel(priceChannel)

            // 4. Updates & Tips (Firebase Console campaigns)
            val updatesChannel = NotificationChannel(
                CHANNEL_ID_UPDATES,
                "Updates & Tips",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Occasional tips and seasonal reminders from SnapReturn"
                group = groupId
            }
            notificationManager.createNotificationChannel(updatesChannel)

            notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ID_SUPPORT)
            notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ID_UPDATES_V1)
        }
    }

    fun showDeadlineReminder(itemsCount: Int, firstItemName: String?) {
        val message = if (itemsCount == 1) {
            "Your return window for $firstItemName expires tomorrow!"
        } else {
            "You have $itemsCount items with return windows expiring tomorrow!"
        }
        showDeadlineReminderWithMessage(message)
    }

    fun showDeadlineReminderWithMessage(
        message: String,
        title: String = "Return Deadline Approaching",
        notificationId: Int = NOTIFICATION_ID,
        customIntent: Intent? = null,
        channelId: String = CHANNEL_ID_RETURN_REMINDERS // Default to return reminders
    ) {
        val intent = customIntent ?: Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        val pendingIntent: PendingIntent = PendingIntent.getActivity(
            context, notificationId, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(context, channelId) // Use the passed channel ID here
            .setSmallIcon(R.drawable.snapreturn_icon_outline)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        with(NotificationManagerCompat.from(context)) {
            try {
                notify(notificationId, builder.build())
            } catch (e: SecurityException) {
                android.util.Log.e("NotificationHelper", "SecurityException: Missing POST_NOTIFICATIONS permission", e)
            }
        }
    }
}

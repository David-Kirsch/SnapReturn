package com.davidkirsch.snapreturn.presentation.utils

import android.content.Intent
import android.util.Log
import com.davidkirsch.snapreturn.MainActivity
import com.davidkirsch.snapreturn.data.repository.FirestoreRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SnapReturnMessagingService : FirebaseMessagingService() {

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var firestoreRepository: FirestoreRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        Log.d("FCM", "Message received from: ${message.from}")

        val data = message.data
        if (data.isNotEmpty()) {
            val action = data["action"]

            if (action == "price_drop_summary") {
                val title = data["title"] ?: "Price Drop Alert! 📉"
                val body = data["body"] ?: "Some of your tracked items have dropped in price!"
                val totalDropped = data["totalDropped"]?.toIntOrNull() ?: 1

                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra("action", "price_drop_summary")
                    putExtra("droppedItemsJson", data["droppedItemsJson"])
                }

                // Uses your existing high-priority channel via NotificationHelper
                notificationHelper.showDeadlineReminderWithMessage(
                    message = body,
                    title = title,
                    notificationId = 300001, // Unique ID for price drop summaries
                    customIntent = intent,
                    channelId = NotificationHelper.CHANNEL_ID_PRICE_ALERTS
                )
            } else if (action == "price_drop") {
                // Single-item drop (e.g. from checkSingleProductPrice after a
                // re-match or instant PRO check). Deep-links straight to the
                // item via MainActivity's existing "price_drop" handler ->
                // homeViewModel.handlePriceDropNotification(...).
                val title = data["title"] ?: "Price Drop Alert! 📉"
                val body = data["body"] ?: "One of your tracked items dropped in price!"

                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra("action", "price_drop")
                    putExtra("receiptId", data["receiptId"])
                    putExtra("itemId", data["itemId"])
                    putExtra("cheaperPrice", data["cheaperPrice"])
                    putExtra("merchantName", data["merchantName"])
                    putExtra("shoppingUrl", data["shoppingUrl"])
                    putExtra("listingsJson", data["listingsJson"])
                }

                notificationHelper.showDeadlineReminderWithMessage(
                    message = body,
                    title = title,
                    notificationId = 300002, // Unique ID for single-item price drops
                    customIntent = intent,
                    channelId = NotificationHelper.CHANNEL_ID_PRICE_ALERTS
                )
            } else if (action == "support_reply") {
                // David replied to a support message from his Telegram. Tapping this
                // notification deep-links straight into the support chat screen via
                // MainActivity's "action" extra handling -> handleSupportReplyNotification().
                val title = data["title"] ?: "New reply from Support"
                val body = data["body"] ?: "David replied to your message."

                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra("action", "support_reply")
                }

                notificationHelper.showDeadlineReminderWithMessage(
                    message = body,
                    title = title,
                    notificationId = 300003, // Unique ID for support chat replies
                    customIntent = intent,
                    channelId = NotificationHelper.CHANNEL_ID_SUPPORT
                )
            }
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("FCM", "New FCM token generated: $token")
        
        // Update token in Firestore
        serviceScope.launch {
            try {
                firestoreRepository.updateFcmToken(token)
            } catch (e: Exception) {
                Log.e("FCM", "Failed to update token on new token event", e)
            }
        }
    }
}

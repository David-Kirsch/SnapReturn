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
            val receiptId = data["receiptId"]
            val itemId = data["itemId"]
            val cheaperPrice = data["cheaperPrice"]?.toDoubleOrNull()
            val merchantName = data["merchantName"]
            val shoppingUrl = data["shoppingUrl"] ?: data["shopping_url"] ?: ""
            val listingsJson = data["listingsJson"] ?: data["listings_json"]

            if (receiptId != null && itemId != null && cheaperPrice != null && merchantName != null) {
                // It's a price drop alert
                val notificationTitle = "Price Drop Alert! 💰"
                val notificationBody = "Found a cheaper price for your item at $merchantName!"

                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra("receiptId", receiptId)
                    putExtra("itemId", itemId)
                    putExtra("cheaperPrice", cheaperPrice)
                    putExtra("merchantName", merchantName)
                    putExtra("shoppingUrl", shoppingUrl)
                    putExtra("listingsJson", listingsJson)
                    putExtra("action", "price_drop")
                }

                notificationHelper.showDeadlineReminderWithMessage(
                    message = notificationBody,
                    title = notificationTitle,
                    notificationId = itemId.hashCode(),
                    customIntent = intent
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

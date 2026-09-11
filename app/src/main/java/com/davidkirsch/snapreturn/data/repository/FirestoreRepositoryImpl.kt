package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of [FirestoreRepository] using Cloud Firestore.
 */
@Singleton
class FirestoreRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : FirestoreRepository {

    private val userId: String?
        get() = auth.currentUser?.uid

    private fun getReceiptsCollection() = userId?.let {
        firestore.collection("users").document(it).collection("receipts")
    }

    override suspend fun saveReceipt(receipt: Receipt) {
        val collection = getReceiptsCollection() 
            ?: throw IllegalStateException("User not authenticated")
        
        if (receipt.id.isNotEmpty()) {
            collection.document(receipt.id).set(receipt).await()
        } else {
            collection.add(receipt).await()
        }
    }

    override suspend fun getReceipts(): List<Receipt> {
        val uid = userId ?: return emptyList()
        return getReceiptsForUser(uid)
    }

    override suspend fun getReceiptsForUser(userId: String): List<Receipt> {
        val snapshot = firestore.collection("users").document(userId).collection("receipts").get().await()
        return snapshot.documents.mapNotNull { doc ->
            doc.toObject(Receipt::class.java)?.copy(id = doc.id)
        }
    }

    override fun getReceiptsFlow(): Flow<List<Receipt>> = callbackFlow {
        val collection = getReceiptsCollection()
        val registration = if (collection != null) {
            collection.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.e("FirestoreRepo", "Listen failed.", error)
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    val receipts = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(Receipt::class.java)?.copy(id = doc.id)
                    }
                    trySend(receipts)
                }
            }
        } else {
            trySend(emptyList())
            null
        }

        // CRITICAL: This removes the listener when the Flow collector is cancelled
        // (e.g., when the ViewModel's scope is cleared or the Composable leaves the tree)
        awaitClose {
            android.util.Log.d("FirestoreRepo", "Closing real-time listener")
            registration?.remove()
        }
    }

    override suspend fun deleteReceipt(receiptId: String) {
        val collection = getReceiptsCollection() 
            ?: throw IllegalStateException("User not authenticated")
        
        collection.document(receiptId).delete().await()
    }

    override suspend fun deleteAllUserReceipts() {
        val collection = getReceiptsCollection() ?: return
        val snapshot = collection.get().await()
        val batch = firestore.batch()
        for (doc in snapshot.documents) {
            batch.delete(doc.reference)
        }
        batch.commit().await()
    }

    override suspend fun updateFcmToken(token: String) {
        val uid = userId ?: return
        val userDocRef = firestore.collection("users").document(uid)
        
        try {
            // Attempt to update only the specific field first
            userDocRef.update("fcmToken", token).await()
        } catch (_: Exception) {
            // If the document doesn't exist (e.g. new user), create it with merge=true
            userDocRef.set(mapOf("fcmToken" to token), com.google.firebase.firestore.SetOptions.merge()).await()
        }
    }

    override suspend fun clearFcmToken() {
        val uid = userId ?: return
        try {
            firestore.collection("users").document(uid)
                .update("fcmToken", FieldValue.delete())
                .await()
        } catch (e: Exception) {
            android.util.Log.e("FirestoreRepo", "Error clearing FCM token", e)
        }
    }

    override suspend fun updateSubscription(tier: SubscriptionTier, expirationDate: Long?) {
        val uid = userId ?: return
        val userDocRef = firestore.collection("users").document(uid)
        
        val data = mapOf(
            "subscriptionTier" to tier.name,
            "subscriptionExpiration" to expirationDate,
            "subscriptionLastUpdated" to com.google.firebase.Timestamp.now()
        )

        try {
            userDocRef.update(data).await()
        } catch (_: Exception) {
            userDocRef.set(data, com.google.firebase.firestore.SetOptions.merge()).await()
        }
    }

    override suspend fun clearSubscription() {
        val uid = userId ?: return
        val userDocRef = firestore.collection("users").document(uid)
        
        val updates = mapOf(
            "subscriptionTier" to FieldValue.delete(),
            "subscriptionExpiration" to FieldValue.delete(),
            "subscriptionLastUpdated" to FieldValue.delete()
        )

        try {
            userDocRef.update(updates).await()
        } catch (e: Exception) {
            android.util.Log.e("FirestoreRepo", "Error clearing subscription data", e)
        }
    }

    override suspend fun getSubscription(): Triple<SubscriptionTier, Long?, Long?>? {
        val uid = userId ?: return null
        return try {
            val document = firestore.collection("users").document(uid).get().await()
            if (document.exists()) {
                val tierName = document.getString("subscriptionTier")
                val expiration = document.getLong("subscriptionExpiration")
                val lastUpdated = document.getTimestamp("subscriptionLastUpdated")?.toDate()?.time
                
                if (tierName != null) {
                    val tier = try {
                        SubscriptionTier.valueOf(tierName)
                    } catch (e: Exception) {
                        SubscriptionTier.FREE
                    }
                    Triple(tier, expiration, lastUpdated)
                } else null
            } else null
        } catch (e: Exception) {
            android.util.Log.e("FirestoreRepo", "Error fetching subscription", e)
            null
        }
    }

    override suspend fun getReceiptById(receiptId: String): Receipt? {
        val uid = userId ?: return null
        return getReceiptById(uid, receiptId)
    }

    override suspend fun getReceiptById(userId: String, receiptId: String): Receipt? {
        return try {
            val snapshot = firestore.collection("users").document(userId).collection("receipts").document(receiptId).get().await()
            snapshot.toObject(Receipt::class.java)?.copy(id = snapshot.id)
        } catch (e: Exception) {
            android.util.Log.e("FirestoreRepo", "Error fetching receipt $receiptId for user $userId", e)
            null
        }
    }

    override suspend fun updateUserLocationAndLanguage(
        locationCode: Int,
        languageCode: String,
        countryIso: String,
        locationName: String
    ) {
        val uid = userId ?: return
        val userDocRef = firestore.collection("users").document(uid)

        val updates = mapOf(
            "locationCode" to locationCode,
            "languageCode" to languageCode,
            "countryIso" to countryIso,
            "locationName" to locationName,
            "locationLastUpdated" to com.google.firebase.Timestamp.now()
        )

        try {
            userDocRef.update(updates).await()
        } catch (_: Exception) {
            userDocRef.set(updates, com.google.firebase.firestore.SetOptions.merge()).await()
        }
    }
}

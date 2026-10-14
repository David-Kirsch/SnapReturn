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
            doc.toReceiptSafe()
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
                        doc.toReceiptSafe()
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

    override suspend fun updateSubscription(
        tier: SubscriptionTier,
        expirationDate: Long?,
        orderId: String?,
        purchaseToken: String?
    ) {
        val uid = userId ?: return
        val userDocRef = firestore.collection("users").document(uid)

        val data = mutableMapOf<String, Any?>(
            "subscriptionTier" to tier.name,
            "subscriptionExpiration" to expirationDate,
            "subscriptionLastUpdated" to com.google.firebase.Timestamp.now()
        )
        // Only set these when the caller actually has fresh purchase info (a purchase,
        // acknowledgement, or active-purchase query) -- a routine tier-only re-sync passes
        // neither, and omitting them here (rather than writing null) leaves whatever was
        // previously recorded in place instead of blanking it out.
        if (orderId != null) data["subscriptionOrderId"] = orderId
        if (purchaseToken != null) data["subscriptionPurchaseToken"] = purchaseToken

        try {
            userDocRef.update(data).await()
        } catch (_: Exception) {
            userDocRef.set(data, com.google.firebase.firestore.SetOptions.merge()).await()
        }
    }

    override suspend fun clearSubscription() {
        val uid = userId ?: return
        clearSubscriptionForUid(uid)
    }

    override suspend fun clearSubscriptionForUid(uid: String) {
        val userDocRef = firestore.collection("users").document(uid)

        val updates = mapOf(
            "subscriptionTier" to FieldValue.delete(),
            "subscriptionExpiration" to FieldValue.delete(),
            "subscriptionLastUpdated" to FieldValue.delete(),
            "subscriptionOrderId" to FieldValue.delete(),
            "subscriptionPurchaseToken" to FieldValue.delete()
        )

        try {
            userDocRef.update(updates).await()
        } catch (e: Exception) {
            android.util.Log.e("FirestoreRepo", "Error clearing subscription data for $uid", e)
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
                    val tier = SubscriptionTier.fromName(tierName)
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
            snapshot.toReceiptSafe()
        } catch (e: Exception) {
            android.util.Log.e("FirestoreRepo", "Error fetching receipt $receiptId for user $userId", e)
            null
        }
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toReceiptSafe(): Receipt? {
        return try {
            this.toObject(Receipt::class.java)?.copy(id = this.id)
        } catch (e: Exception) {
            android.util.Log.w("FirestoreRepo", "Standard deserialization failed for receipt $id, falling back to resilient manual parsing: ${e.message}")
            try {
                val data = this.data ?: return null
                val merchantName = data["merchantName"] as? String ?: ""
                val merchantAddress = data["merchantAddress"] as? String
                val purchaseDateString = data["purchaseDateString"] as? String ?: java.time.LocalDate.now().toString()
                val totalAmount = (data["totalAmount"] as? Number)?.toDouble() ?: 0.0
                val imageUri = data["imageUri"] as? String
                val barcodeValue = data["barcodeValue"] as? String
                val barcodeFormat = data["barcodeFormat"] as? String
                val rawOcrText = data["rawOcrText"] as? String
                val isPurchaseDateFound = data["isPurchaseDateFound"] as? Boolean ?: true
                val returnPolicy = data["returnPolicy"] as? String
                val merchantFaviconUrl = data["merchantFaviconUrl"] as? String
                val paymentMethod = data["paymentMethod"] as? String
                val currency = data["currency"] as? String ?: "USD"
                val createdAt = (data["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
                val updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()

                val rawItems = data["items"] as? List<*> ?: emptyList<Any>()
                val parsedItems = rawItems.mapNotNull { itemObj ->
                    (itemObj as? Map<*, *>)?.let { itemMap ->
                        val id = itemMap["id"]?.toString() ?: ""
                        val receiptId = itemMap["receiptId"]?.toString() ?: this.id
                        val itemName = itemMap["itemName"]?.toString() ?: itemMap["name"]?.toString() ?: ""
                        val description = itemMap["description"]?.toString()
                        val quantity = (itemMap["quantity"] as? Number)?.toInt() ?: 1
                        val unitPrice = (itemMap["unitPrice"] as? Number)?.toDouble() ?: (itemMap["price"] as? Number)?.toDouble() ?: 0.0
                        val totalPrice = (itemMap["totalPrice"] as? Number)?.toDouble() ?: unitPrice
                        val returnDeadlineDateString = itemMap["returnDeadlineDateString"]?.toString()
                        val returnPolicyDays = (itemMap["returnPolicyDays"] as? Number)?.toInt()
                        val returnPolicySource = itemMap["returnPolicySource"]?.toString()
                        val returnPolicySourceUrl = itemMap["returnPolicySourceUrl"]?.toString()
                        val statutoryRightsSummary = itemMap["statutoryRightsSummary"]?.toString()
                        val returnPolicyVerified = itemMap["returnPolicyVerified"] as? Boolean ?: false
                        val category = itemMap["category"]?.toString() ?: "Other"
                        val originalCategory = itemMap["originalCategory"]?.toString()
                        val notes = itemMap["notes"]?.toString()
                        val imageUriItem = itemMap["imageUri"]?.toString()
                        val barcodeValueItem = itemMap["barcodeValue"]?.toString()
                        val barcodeFormatItem = itemMap["barcodeFormat"]?.toString()
                        val confidence = itemMap["confidence"]?.toString()
                        val isDeadlineManuallyEdited = itemMap["isDeadlineManuallyEdited"] as? Boolean ?: false
                        val merchantNameItem = itemMap["merchantName"]?.toString() ?: merchantName
                        val brand = itemMap["brand"]?.toString()
                        val purchaseDateStringItem = itemMap["purchaseDateString"]?.toString() ?: purchaseDateString
                        val calendarEventId = (itemMap["calendarEventId"] as? Number)?.toLong()
                        val isReturned = itemMap["isReturned"] as? Boolean ?: false
                        val returnedAt = (itemMap["returnedAt"] as? Number)?.toLong()
                        val factualReturnDate = itemMap["factualReturnDate"] as? Boolean ?: false
                        val isCorrected = itemMap["isCorrected"] as? Boolean ?: false
                        val hasWarranty = itemMap["hasWarranty"] as? Boolean ?: false
                        val warrantyMonths = (itemMap["warrantyMonths"] as? Number)?.toInt() ?: 0
                        val warrantyExpiryDateString = itemMap["warrantyExpiryDateString"]?.toString()
                        val warrantyType = itemMap["warrantyType"]?.toString()
                        val warrantyProviderName = itemMap["warrantyProviderName"]?.toString()
                        val claimPortalUrl = itemMap["claimPortalUrl"]?.toString()
                        val supportPhone = itemMap["supportPhone"]?.toString()
                        val serialNumber = itemMap["serialNumber"]?.toString()
                        val paymentMethodItem = itemMap["paymentMethod"]?.toString()
                        
                        val priceTrackingActive = when (val activeVal = itemMap["priceTrackingActive"]) {
                            is Boolean -> activeVal
                            is String -> activeVal.lowercase() == "true" || activeVal == "1"
                            is Number -> activeVal.toInt() != 0
                            else -> true
                        }

                        // Resilient priceTrackingUntil conversion: handles Long, Number, or String ("1773532800000")
                        val priceTrackingUntil = when (val untilVal = itemMap["priceTrackingUntil"]) {
                            is Number -> untilVal.toLong()
                            is String -> untilVal.toLongOrNull()
                            else -> null
                        }

                        val merchantFaviconUrlItem = itemMap["merchantFaviconUrl"]?.toString()
                        val stockImageUrl = itemMap["stockImageUrl"]?.toString() ?: ""
                        val lastAlertedPrice = (itemMap["lastAlertedPrice"] as? Number)?.toDouble() ?: itemMap["lastAlertedPrice"]?.toString()?.toDoubleOrNull()
                        val lastAlertedMerchant = itemMap["lastAlertedMerchant"]?.toString()
                        val lastAlertedUrl = itemMap["lastAlertedUrl"]?.toString()
                        val lastAlertedListingsJson = itemMap["lastAlertedListingsJson"]?.toString()
                        val productId = itemMap["productId"]?.toString()
                        val currencyItem = itemMap["currency"]?.toString() ?: currency
                        val createdAtItem = (itemMap["createdAt"] as? Number)?.toLong() ?: createdAt
                        val updatedAtItem = (itemMap["updatedAt"] as? Number)?.toLong() ?: updatedAt

                        com.davidkirsch.snapreturn.domain.model.ReceiptItem(
                            id = id,
                            receiptId = receiptId,
                            itemName = itemName,
                            description = description,
                            quantity = quantity,
                            unitPrice = unitPrice,
                            totalPrice = totalPrice,
                            returnDeadlineDateString = returnDeadlineDateString,
                            returnPolicyDays = returnPolicyDays,
                            returnPolicySource = returnPolicySource,
                            returnPolicySourceUrl = returnPolicySourceUrl,
                            statutoryRightsSummary = statutoryRightsSummary,
                            returnPolicyVerified = returnPolicyVerified,
                            category = category,
                            originalCategory = originalCategory,
                            notes = notes,
                            imageUri = imageUriItem,
                            barcodeValue = barcodeValueItem,
                            barcodeFormat = barcodeFormatItem,
                            confidence = confidence,
                            isDeadlineManuallyEdited = isDeadlineManuallyEdited,
                            merchantName = merchantNameItem,
                            brand = brand,
                            purchaseDateString = purchaseDateStringItem,
                            calendarEventId = calendarEventId,
                            isReturned = isReturned,
                            returnedAt = returnedAt,
                            factualReturnDate = factualReturnDate,
                            isCorrected = isCorrected,
                            hasWarranty = hasWarranty,
                            warrantyMonths = warrantyMonths,
                            warrantyExpiryDateString = warrantyExpiryDateString,
                            warrantyType = warrantyType,
                            warrantyProviderName = warrantyProviderName,
                            claimPortalUrl = claimPortalUrl,
                            supportPhone = supportPhone,
                            serialNumber = serialNumber,
                            paymentMethod = paymentMethodItem,
                            priceTrackingActive = priceTrackingActive,
                            priceTrackingUntil = priceTrackingUntil,
                            merchantFaviconUrl = merchantFaviconUrlItem,
                            stockImageUrl = stockImageUrl,
                            lastAlertedPrice = lastAlertedPrice,
                            lastAlertedMerchant = lastAlertedMerchant,
                            lastAlertedUrl = lastAlertedUrl,
                            lastAlertedListingsJson = lastAlertedListingsJson,
                            productId = productId,
                            receiptLineText = itemMap["receiptLineText"]?.toString(),
                            storeItemNumber = itemMap["storeItemNumber"]?.toString(),
                            matchStatus = itemMap["matchStatus"]?.toString(),
                            pendingMatchJson = itemMap["pendingMatchJson"]?.toString(),
                            currency = currencyItem,
                            createdAt = createdAtItem,
                            updatedAt = updatedAtItem
                        )
                    }
                }

                Receipt(
                    id = this.id,
                    merchantName = merchantName,
                    merchantAddress = merchantAddress,
                    purchaseDateString = purchaseDateString,
                    totalAmount = totalAmount,
                    items = parsedItems,
                    imageUri = imageUri,
                    barcodeValue = barcodeValue,
                    barcodeFormat = barcodeFormat,
                    rawOcrText = rawOcrText,
                    isPurchaseDateFound = isPurchaseDateFound,
                    returnPolicy = returnPolicy,
                    merchantFaviconUrl = merchantFaviconUrl,
                    paymentMethod = paymentMethod,
                    currency = currency,
                    createdAt = createdAt,
                    updatedAt = updatedAt
                )
            } catch (e2: Exception) {
                android.util.Log.e("FirestoreRepo", "Failed to manually parse receipt $id: ${e2.message}", e2)
                null
            }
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

    override suspend fun updateUserPostalCode(postalCode: String) {
        val uid = userId ?: return
        val value: Any = postalCode.trim().ifEmpty { FieldValue.delete() }
        firestore.collection("users").document(uid)
            .set(mapOf("postalCode" to value), com.google.firebase.firestore.SetOptions.merge())
            .await()
    }

    override suspend fun updateUserTemporaryPriceTracking(untilMs: Long) {
        val uid = userId ?: return
        val userDocRef = firestore.collection("users").document(uid)

        val updates = mapOf(
            "temporaryPriceTrackingUntil" to untilMs,
            "temporaryPriceTrackingLastUpdated" to com.google.firebase.Timestamp.now()
        )

        try {
            userDocRef.update(updates).await()
        } catch (_: Exception) {
            userDocRef.set(updates, com.google.firebase.firestore.SetOptions.merge()).await()
        }
    }

    override fun getUserDocFlow(): Flow<Map<String, Any?>?> = callbackFlow {
        val uid = userId
        if (uid == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }

        val registration = firestore.collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.e("FirestoreRepo", "User doc listen failed", error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.data)
            }

        awaitClose {
            registration.remove()
        }
    }
}

package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.Receipt
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for Cloud Firestore operations.
 */
interface FirestoreRepository {
    /**
     * Saves a receipt object directly into the user's receipts subcollection.
     * Path: users/{userId}/receipts
     */
    suspend fun saveReceipt(receipt: Receipt)

    /**
     * Fetches and returns all receipts for the current user.
     * Maps Firestore documents directly to Receipt objects.
     */
    suspend fun getReceipts(): List<Receipt>

    /**
     * Fetches and returns all receipts for a specific user.
     */
    suspend fun getReceiptsForUser(userId: String): List<Receipt>

    /**
     * Continuous stream of receipts for the current user.
     */
    fun getReceiptsFlow(): Flow<List<Receipt>>

    /**
     * Deletes a receipt from the user's cloud collection.
     */
    suspend fun deleteReceipt(receiptId: String)

    /**
     * Deletes all receipts for the current user.
     */
    suspend fun deleteAllUserReceipts()

    /**
     * Updates the user's FCM token in their root document.
     * Path: users/{userId}
     */
    suspend fun updateFcmToken(token: String)

    /**
     * Removes the user's FCM token from their root document.
     * Path: users/{userId}
     */
    suspend fun clearFcmToken()

    /**
     * Updates the user's subscription tier and expiration date in their root document.
     * Path: users/{userId}
     */
    suspend fun updateSubscription(tier: com.davidkirsch.snapreturn.domain.model.SubscriptionTier, expirationDate: Long?)

    /**
     * Removes the user's subscription tier and expiration from their root document.
     * Path: users/{userId}
     */
    suspend fun clearSubscription()

    /**
     * Fetches the user's subscription tier and expiration from Firestore.
     * Returns null if no subscription data exists.
     */
    suspend fun getSubscription(): Triple<com.davidkirsch.snapreturn.domain.model.SubscriptionTier, Long?, Long?>?

    /**
     * Fetches a specific receipt by ID from the user's cloud collection.
     * Path: users/{userId}/receipts/{receiptId}
     */
    suspend fun getReceiptById(receiptId: String): Receipt?

    /**
     * Fetches a specific receipt by ID and explicit userId.
     */
    suspend fun getReceiptById(userId: String, receiptId: String): Receipt?

    /**
     * Updates the user's location, language, and country code settings in their root document.
     * Path: users/{userId}
     */
    suspend fun updateUserLocationAndLanguage(
        locationCode: Int,
        languageCode: String,
        countryIso: String,
        locationName: String
    )

    /**
     * Syncs the user's product-search source preferences (Google Shopping / Amazon) to their
     * root document, so server-side background jobs (processUserPrices, processUserWishlistPrices)
     * that have no live client session to ask can still respect the same opt-in choice.
     * Path: users/{userId}
     */
    suspend fun updateUserSearchSourcePreferences(
        includeGoogleShopping: Boolean,
        includeAmazon: Boolean
    )

    /**
     * Updates the user's temporary price tracking expiration timestamp in their root document.
     * Path: users/{userId}
     */
    suspend fun updateUserTemporaryPriceTracking(untilMs: Long)

    /**
     * Real-time stream of the current user's root document.
     * Path: users/{userId}
     */
    fun getUserDocFlow(): Flow<Map<String, Any?>?>
}

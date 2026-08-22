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
}

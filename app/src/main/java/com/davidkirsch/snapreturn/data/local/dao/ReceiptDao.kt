package com.davidkirsch.snapreturn.data.local.dao

import androidx.room.*
import com.davidkirsch.snapreturn.data.local.entities.ReceiptEntity
import com.davidkirsch.snapreturn.data.local.entities.ReceiptItemEntity
import com.davidkirsch.snapreturn.data.local.entities.PriceDropSavingsEventEntity
import kotlinx.coroutines.flow.Flow

/**
 * Room DAO for Receipt and ReceiptItem entities.
 */
@Dao
interface ReceiptDao {

    // ===== Receipt Operations =====

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceipt(receipt: ReceiptEntity): Long

    @Query("SELECT * FROM receipts WHERE id = :receiptId")
    fun getReceiptById(receiptId: Long): Flow<ReceiptEntity?>

    @Query("SELECT * FROM receipts ORDER BY createdAt DESC")
    fun getAllReceipts(): Flow<List<ReceiptEntity>>

    @Update
    suspend fun updateReceipt(receipt: ReceiptEntity)

    @Query("UPDATE receipts SET updatedAt = :timestamp WHERE id = :receiptId")
    suspend fun updateReceiptTimestamp(receiptId: Long, timestamp: Long)

    @Delete
    suspend fun deleteReceipt(receipt: ReceiptEntity)

    @Query("DELETE FROM receipts")
    suspend fun deleteAllReceipts()

    @Query("DELETE FROM price_drop_savings_events")
    suspend fun deleteAllPriceDropSavingsEvents()

    // Wipes ALL local data tied to the signed-in user -- receipts/items (which
    // cascade-delete via their foreign key) plus the price-drop savings ledger,
    // which is intentionally NOT foreign-keyed to receipts (see
    // PriceDropSavingsEvent's doc comment) and so would otherwise survive a
    // sign-out/account-switch and leak into the next signed-in user's Insights.
    // Always call this (not deleteAllReceipts alone) whenever local data needs
    // to be cleared for identity reasons.
    @Transaction
    suspend fun clearAllLocalData() {
        deleteAllReceipts()
        deleteAllPriceDropSavingsEvents()
    }

    @Query("SELECT COUNT(*) FROM receipts")
    fun getReceiptCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM receipt_items")
    fun getItemCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM receipt_items WHERE receiptId = :receiptId")
    suspend fun getItemCountByReceiptId(receiptId: Long): Int

    // ===== Receipt Item Operations =====

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceiptItem(item: ReceiptItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceiptItems(items: List<ReceiptItemEntity>): List<Long>

    @Query("SELECT * FROM receipt_items WHERE receiptId = :receiptId ORDER BY createdAt DESC")
    fun getItemsByReceiptId(receiptId: Long): Flow<List<ReceiptItemEntity>>

    @Query("SELECT * FROM receipt_items WHERE id = :itemId")
    fun getReceiptItemById(itemId: Long): Flow<ReceiptItemEntity?>

    @Update
    suspend fun updateReceiptItem(item: ReceiptItemEntity)

    @Update
    suspend fun updateReceiptItems(items: List<ReceiptItemEntity>)

    @Delete
    suspend fun deleteReceiptItem(item: ReceiptItemEntity)

    @Query("SELECT * FROM receipt_items WHERE returnDeadlineDate >= :nowMs AND isReturned = 0 ORDER BY returnDeadlineDate ASC")
    fun getUpcomingItems(nowMs: Long): Flow<List<ReceiptItemEntity>>

    @Query("SELECT * FROM receipt_items WHERE returnDeadlineDate >= :startMs AND returnDeadlineDate <= :endMs AND isReturned = 0")
    suspend fun getItemsExpiringBetween(startMs: Long, endMs: Long): List<ReceiptItemEntity>

    // isReturned = 0: a returned item shouldn't still get "test it for defects"
    // pushes. warrantyReminderSent = 0: once the 30-day heads-up has gone out for
    // an item's current warrantyExpiryDate, don't repeat it every day the window
    // is re-checked (see DeadlineReminderWorker + markWarrantyReminderSent).
    @Query("SELECT * FROM receipt_items WHERE hasWarranty = 1 AND isReturned = 0 AND warrantyReminderSent = 0 AND warrantyExpiryDate >= :startMs AND warrantyExpiryDate <= :endMs")
    suspend fun getItemsWithWarrantyExpiringBetween(startMs: Long, endMs: Long): List<ReceiptItemEntity>

    @Query("UPDATE receipt_items SET warrantyReminderSent = 1 WHERE id IN (:ids)")
    suspend fun markWarrantyReminderSent(ids: List<Long>)

    @Query("SELECT * FROM receipt_items WHERE returnDeadlineDate < :nowMs AND isReturned = 0 ORDER BY returnDeadlineDate DESC")
    fun getExpiredItems(nowMs: Long): Flow<List<ReceiptItemEntity>>

    @Query("SELECT * FROM receipt_items WHERE isReturned = 0 ORDER BY returnDeadlineDate ASC")
    fun getAllUnreturnedItems(): Flow<List<ReceiptItemEntity>>

    @Query("SELECT * FROM receipt_items ORDER BY returnDeadlineDate ASC")
    fun getAllItems(): Flow<List<ReceiptItemEntity>>

    @Query("SELECT * FROM receipt_items WHERE receiptId = :receiptId AND isReturned = 0 ORDER BY returnDeadlineDate ASC")
    fun getUnreturnedItemsByReceipt(receiptId: Long): Flow<List<ReceiptItemEntity>>

    @Query("SELECT COUNT(*) FROM receipt_items WHERE imageUri = :imageUri")
    suspend fun countItemsWithImageUri(imageUri: String): Int

    @Transaction
    suspend fun upsertReceiptWithItems(receipt: ReceiptEntity, items: List<ReceiptItemEntity>): Long {
        val receiptId = insertReceipt(receipt)
        val itemsToInsert = items.map { it.copy(receiptId = receiptId) }
        insertReceiptItems(itemsToInsert)
        return receiptId
    }

    // ===== Price Drop Savings Events (Insights screen history) =====

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPriceDropSavingsEvent(event: PriceDropSavingsEventEntity): Long

    @Query("SELECT * FROM price_drop_savings_events ORDER BY detectedAt DESC")
    fun getAllPriceDropSavingsEvents(): Flow<List<PriceDropSavingsEventEntity>>

    // Used to dedupe: only log a new event when the tracked price actually
    // moved since the last one we recorded for this item (see
    // SyncManager.maybeLogPriceDropSavings).
    @Query("SELECT * FROM price_drop_savings_events WHERE itemId = :itemId ORDER BY detectedAt DESC LIMIT 1")
    suspend fun getLatestPriceDropSavingsEventForItem(itemId: Long): PriceDropSavingsEventEntity?
}

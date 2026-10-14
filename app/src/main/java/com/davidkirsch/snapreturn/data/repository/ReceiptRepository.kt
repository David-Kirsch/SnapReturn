package com.davidkirsch.snapreturn.data.repository

import android.graphics.Bitmap
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for receipt operations.
 * Defines the contract for all receipt data access (local caching + remote Gemini parsing).
 *
 * Implementation handles:
 * - Local Room database persistence
 * - Remote Gemini AI parsing of OCR text
 * - Error handling and data validation
 * - Flow-based reactive updates for Compose
 */
interface ReceiptRepository {

    /**
     * Scan a receipt from a list of bitmaps (supports multi-page long receipts).
     * 1. Send images to Gemini API for structured parsing
     * 2. Extract merchant, items, return deadlines
     * 3. Persist to local database
     * 4. Return parsed receipt or throw exception
     */
    suspend fun scanReceipt(bitmaps: List<Bitmap>): Result<Receipt>

    /**
     * Scan a receipt that's already been parsed
     */
    suspend fun scanReceipt(receipt: Receipt): Result<Receipt>

    /**
     * Retrieve a single receipt by ID from local cache.
     */
    fun getReceiptById(receiptId: Long): Flow<Receipt?>

    /**
     * Retrieve a single item by ID.
     */
    suspend fun getItemById(itemId: Long): ReceiptItem?

    /**
     * Retrieve all receipts, ordered by creation date (newest first).
     */
    fun getAllReceipts(): Flow<List<Receipt>>

    /**
     * Retrieve all receipts with their items (eager load relationship).
     */
    fun getAllReceiptsWithItems(): Flow<List<Receipt>>

    /**
     * Update an existing receipt (e.g., manual merchant name correction).
     */
    suspend fun updateReceipt(receipt: Receipt): Result<Unit>

    /**
     * Delete a receipt and its items from local cache.
     */
    suspend fun deleteReceipt(receiptId: Long): Result<Unit>

    /**
     * Update an existing receipt item (e.g., price, deadline, notes).
     */
    suspend fun updateReceiptItem(item: ReceiptItem): Result<Unit>

    /**
     * Search products for item correction (Phase 1 search re-run).
     */
    suspend fun searchProducts(query: String, merchant: String, brand: String?, receiptId: String? = null): Result<List<GeminiReceiptParser.ProductSearchResult>>

    /**
     * Correct and enrich a receipt item with selected product ID (Phase 2 SEO enrichment).
     */
    suspend fun correctAndEnrichItem(itemId: Long, productId: String, stockImageUrl: String?, productTitle: String? = null, productBrand: String? = null): Result<ReceiptItem>

    /**
     * Update multiple receipt items in a single transaction.
     */
    suspend fun updateReceiptItems(items: List<ReceiptItem>): Result<Unit>

    /**
     * Mark an item as returned/completed by receipt and item ID.
     */
    suspend fun markItemAsReturned(receiptId: Long, itemId: Long): Result<Unit>

    /**
     * Mark an item as returned/completed by item ID only.
     */
    suspend fun markItemAsReturned(itemId: Long): Result<Unit>

    /**
     * Revert a returned item back to active state.
     */
    suspend fun unmarkItemAsReturned(itemId: Long): Result<Unit>

    /**
     * Delete an item and its associated resources.
     */
    suspend fun deleteReceiptItem(itemId: Long): Result<Unit>

    /**
     * Get all unreturned items (both upcoming and expired).
     */
    fun getAllUnreturnedItems(): Flow<List<ReceiptItem>>

    /**
     * Get all items including returned ones.
     */
    fun getAllItems(): Flow<List<ReceiptItem>>

    /**
     * Get all items with upcoming return deadlines (for reminders/notifications).
     */
    fun getUpcomingItems(): Flow<List<ReceiptItem>>

    /**
     * Get all items with upcoming return deadlines within target date in milliseconds.
     */
    fun getUpcomingItems(targetDateMillis: Long): Flow<List<ReceiptItem>>

    /**
     * Get items expiring between two timestamps.
     */
    suspend fun getItemsExpiringBetween(startMs: Long, endMs: Long): List<ReceiptItem>

    suspend fun getItemsWithWarrantyExpiringBetween(startMs: Long, endMs: Long): List<ReceiptItem>

    /**
     * Marks the "warranty expiring soon" reminder as sent for the given item ids,
     * so DeadlineReminderWorker's widened lookback window doesn't re-notify for
     * them every day. See ReceiptItemEntity.warrantyReminderSent.
     */
    suspend fun markWarrantyReminderSent(itemIds: List<String>)

    /**
     * Get all items with expired return deadlines (for archival/cleanup).
     */
    fun getExpiredItems(): Flow<List<ReceiptItem>>

    /**
     * Get receipt count (for UI empty state checks).
     */
    fun getReceiptCount(): Flow<Int>

    /**
     * Get total item count.
     */
    fun getItemCount(): Flow<Int>

    /**
     * Clear all cached receipts (user logout, cache reset).
     */
    suspend fun clearAllReceipts(): Result<Unit>

    // ===== Price Drop Savings Events (Insights screen history) =====

    /**
     * Logs one detected price drop to the savings history ledger. See
     * PriceDropSavingsEvent's doc comment for why this is append-only.
     */
    suspend fun logPriceDropSavingsEvent(event: com.davidkirsch.snapreturn.domain.model.PriceDropSavingsEvent)

    /**
     * All logged price-drop savings events, newest first.
     */
    fun getAllPriceDropSavingsEvents(): Flow<List<com.davidkirsch.snapreturn.domain.model.PriceDropSavingsEvent>>

    /**
     * Most recent savings event logged for [itemId], if any -- used to dedupe
     * so the same price isn't logged as a "new" drop on every sync tick.
     */
    suspend fun getLatestPriceDropSavingsEventForItem(itemId: Long): com.davidkirsch.snapreturn.domain.model.PriceDropSavingsEvent?
}

package com.davidkirsch.snapreturn.domain.usecase

import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.presentation.utils.CalendarSyncManager
import javax.inject.Inject

/**
 * SaveReceiptWithSelectedItemsUseCase - Saves receipt with only user-selected items
 * and creates calendar events for each item.
 */
class SaveReceiptWithSelectedItemsUseCase @Inject constructor(
    private val repository: ReceiptRepository,
    private val calendarSync: CalendarSyncManager
) {
    /**
     * Save receipt to database with only selected items.
     * Upserts calendar events for selected items immediately if permissions are available.
     * @param receipt Receipt with already-filtered selected items
     * @param selectedItemIndices Original indices (not used anymore, kept for API compatibility)
     */
    suspend fun execute(receipt: Receipt, selectedItemIndices: Set<Int>): Result<Receipt> {
        return try {
            val selectedItems = receipt.items

            android.util.Log.d("SaveReceiptUseCase", "Saving receipt with ${selectedItems.size} items")
            
            val saveResult = repository.scanReceipt(receipt)
            
            if (saveResult.isFailure) {
                android.util.Log.e("SaveReceiptUseCase", "Failed to save receipt: ${saveResult.exceptionOrNull()?.message}")
                return saveResult
            }

            // Get the receipt with database IDs assigned
            var savedReceipt = saveResult.getOrNull()!!
            
            // Upsert calendar events immediately for saved items with valid return policies
            if (calendarSync.hasCalendarPermissions()) {
                val syncedItems = savedReceipt.items.map { item ->
                    if ((item.returnPolicyDays ?: -1) >= 0 && item.returnDeadlineDateString != null && !item.isReturned && item.calendarEventId == null) {
                        val eventId = calendarSync.upsertReturnDeadlineEvent(item)
                        if (eventId != null) item.copy(calendarEventId = eventId) else item
                    } else item
                }
                
                val hasNewCalendarIds = syncedItems.zip(savedReceipt.items).any { (new, old) -> new.calendarEventId != old.calendarEventId }
                if (hasNewCalendarIds) {
                    repository.updateReceiptItems(syncedItems)
                    val syncedCount = syncedItems.count { it.calendarEventId != null }
                    calendarSync.notifyCalendarChanged(showToast = true, itemCount = syncedCount)
                    savedReceipt = savedReceipt.copy(items = syncedItems)
                }
            }

            android.util.Log.d("SaveReceiptUseCase", "Receipt saved successfully with ${savedReceipt.items.size} items.")

            Result.success(savedReceipt)
        } catch (e: Exception) {
            android.util.Log.e("SaveReceiptUseCase", "Exception saving receipt", e)
            Result.failure(e)
        }
    }
}

package com.receipt2task.app.domain.usecase

import com.receipt2task.app.data.repository.ReceiptRepository
import com.receipt2task.app.domain.model.Receipt
import com.receipt2task.app.presentation.utils.CalendarSyncManager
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
     * Save receipt to database with only selected items and create calendar events
     * @param receipt Receipt with already-filtered selected items
     * @param selectedItemIndices Original indices (not used anymore, kept for API compatibility)
     */
    suspend fun execute(receipt: Receipt, selectedItemIndices: Set<Int>): Result<Receipt> {
        return try {
            // The receipt already has only the selected items filtered by the ViewModel
            val selectedItems = receipt.items

            android.util.Log.d("SaveReceiptUseCase", "Saving receipt with ${selectedItems.size} items")
            selectedItems.forEachIndexed { idx, item ->
                android.util.Log.d("SaveReceiptUseCase", "  Item $idx: ${item.itemName}, deadline: ${item.returnDeadlineDate}")
            }

            val saveResult = repository.scanReceipt(receipt)
            
            if (saveResult.isFailure) {
                android.util.Log.e("SaveReceiptUseCase", "Failed to save receipt: ${saveResult.exceptionOrNull()?.message}")
                return saveResult
            }

            // Get the receipt with database IDs assigned
            val savedReceipt = saveResult.getOrNull()!!
            android.util.Log.d("SaveReceiptUseCase", "Receipt saved successfully with ${savedReceipt.items.size} items")

            // Create calendar events for each saved item (now with proper IDs)
            savedReceipt.items.forEach { item ->
                android.util.Log.d("SaveReceiptUseCase", "Creating calendar event for ${item.itemName} (ID: ${item.id})")
                val eventId = calendarSync.upsertReturnDeadlineEvent(item)
                
                if (eventId != null) {
                    android.util.Log.d("SaveReceiptUseCase", "Calendar event created: $eventId")
                    // Update the item with the calendar event ID
                    val updatedItem = item.copy(calendarEventId = eventId)
                    repository.updateReceiptItem(updatedItem)
                } else {
                    android.util.Log.w("SaveReceiptUseCase", "No calendar event created for ${item.itemName}")
                }
            }

            // Notify calendar apps that events have been added for faster refresh
            calendarSync.notifyCalendarChanged()

            android.util.Log.d("SaveReceiptUseCase", "✅ All items saved successfully")
            Result.success(savedReceipt)
        } catch (e: Exception) {
            android.util.Log.e("SaveReceiptUseCase", "Exception saving receipt", e)
            Result.failure(e)
        }
    }
}

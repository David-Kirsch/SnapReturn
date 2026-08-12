package com.snapreturn.app.domain.usecase

import com.snapreturn.app.data.repository.ReceiptRepository
import com.snapreturn.app.domain.model.ReceiptItem
import com.snapreturn.app.presentation.utils.CalendarSyncManager
import javax.inject.Inject

/**
 * DeleteReceiptItemUseCase - Deletes a receipt item and its associated calendar event
 */
class DeleteReceiptItemUseCase @Inject constructor(
    private val repository: ReceiptRepository,
    private val calendarSync: CalendarSyncManager
) {
    suspend fun execute(item: ReceiptItem): Result<Unit> {
        return try {
            android.util.Log.d("DeleteItemUseCase", "Deleting item: ${item.itemName} (ID: ${item.id})")
            
            // Delete calendar event first if it exists
            if (item.calendarEventId != null) {
                val deleted = calendarSync.deleteReturnDeadlineEvent(item.calendarEventId)
                android.util.Log.d("DeleteItemUseCase", "Calendar event deleted: $deleted")
            }
            
            // Mark item as returned (removes from upcoming items list)
            val itemId = item.id.toLongOrNull() ?: return Result.failure(Exception("Invalid item ID"))
            repository.markItemAsReturned(itemId)
            
            android.util.Log.d("DeleteItemUseCase", "✅ Item marked as returned")
            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("DeleteItemUseCase", "Error deleting item", e)
            Result.failure(e)
        }
    }
}

package com.davidkirsch.snapreturn.domain.usecase

import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.presentation.utils.CalendarSyncManager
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
            
            // Delete from database and cleanup storage
            val itemId = item.id.toLongOrNull() ?: return Result.failure(Exception("Invalid item ID"))
            repository.deleteReceiptItem(itemId)
            
            android.util.Log.d("DeleteItemUseCase", "✅ Item and resources deleted")
            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("DeleteItemUseCase", "Error deleting item", e)
            Result.failure(e)
        }
    }
}

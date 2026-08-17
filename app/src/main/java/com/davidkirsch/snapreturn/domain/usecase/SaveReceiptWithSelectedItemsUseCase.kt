package com.davidkirsch.snapreturn.domain.usecase

import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.Receipt
import javax.inject.Inject

/**
 * SaveReceiptWithSelectedItemsUseCase - Saves receipt with only user-selected items
 * and creates calendar events for each item.
 */
class SaveReceiptWithSelectedItemsUseCase @Inject constructor(
    private val repository: ReceiptRepository
) {
    /**
     * Save receipt to database with only selected items.
     * Calendar events will be created automatically by the background observer.
     * @param receipt Receipt with already-filtered selected items
     * @param selectedItemIndices Original indices (not used anymore, kept for API compatibility)
     */
    suspend fun execute(receipt: Receipt, selectedItemIndices: Set<Int>): Result<Receipt> {
        return try {
            // The receipt already has only the selected items filtered by the ViewModel
            val selectedItems = receipt.items

            android.util.Log.d("SaveReceiptUseCase", "Saving receipt with ${selectedItems.size} items")
            
            val saveResult = repository.scanReceipt(receipt)
            
            if (saveResult.isFailure) {
                android.util.Log.e("SaveReceiptUseCase", "Failed to save receipt: ${saveResult.exceptionOrNull()?.message}")
                return saveResult
            }

            // Get the receipt with database IDs assigned
            val savedReceipt = saveResult.getOrNull()!!
            android.util.Log.d("SaveReceiptUseCase", "Receipt saved successfully with ${savedReceipt.items.size} items. ViewModel will handle calendar sync.")

            Result.success(savedReceipt)
        } catch (e: Exception) {
            android.util.Log.e("SaveReceiptUseCase", "Exception saving receipt", e)
            Result.failure(e)
        }
    }
}

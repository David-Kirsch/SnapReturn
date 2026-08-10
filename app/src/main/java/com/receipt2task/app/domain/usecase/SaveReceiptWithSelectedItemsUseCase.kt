package com.receipt2task.app.domain.usecase

import com.receipt2task.app.data.repository.ReceiptRepository
import com.receipt2task.app.domain.model.Receipt
import com.receipt2task.app.domain.model.ReceiptItem

/**
 * SaveReceiptWithSelectedItemsUseCase - Saves receipt with only user-selected items
 */
class SaveReceiptWithSelectedItemsUseCase(
    private val repository: ReceiptRepository
) {
    /**
     * Save receipt to database with only selected items
     * @param receipt Original parsed receipt
     * @param selectedItemIndices Set of indices of items to keep (0-based)
     */
    suspend fun execute(receipt: Receipt, selectedItemIndices: Set<Int>): Result<Receipt> {
        return try {
            val selectedItems = receipt.items
                .filterIndexed { index, _ -> selectedItemIndices.contains(index) }

            val receiptWithSelectedItems = receipt.copy(items = selectedItems)
            repository.scanReceipt(receiptWithSelectedItems)

            Result.success(receiptWithSelectedItems)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

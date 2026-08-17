package com.davidkirsch.snapreturn.domain.usecase

import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * MarkItemAsReturnedUseCase - Updates item status to returned
 * and removes it from active tracking
 */
class MarkItemAsReturnedUseCase @Inject constructor(
    private val repository: ReceiptRepository
) {
    /**
     * Mark a receipt item as successfully returned
     * @param receiptId ID of the receipt
     * @param itemId ID of the item to mark as returned
     * @return Result<Unit> indicating success or failure
     */
    suspend fun execute(receiptId: Long, itemId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            repository.markItemAsReturned(receiptId, itemId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

package com.davidkirsch.snapreturn.domain.usecase

import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import javax.inject.Inject

/**
 * UpdateReceiptItemsUseCase - Updates multiple receipt items in batch
 */
class UpdateReceiptItemsUseCase @Inject constructor(
    private val repository: ReceiptRepository
) {
    suspend fun execute(items: List<ReceiptItem>): Result<Unit> =
        repository.updateReceiptItems(items)
}

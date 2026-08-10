package com.receipt2task.app.domain.usecase

import com.receipt2task.app.data.repository.ReceiptRepository
import com.receipt2task.app.domain.model.ReceiptItem

class UpdateReceiptItemUseCase(
    private val repository: ReceiptRepository
) {
    suspend fun execute(item: ReceiptItem): Result<Unit> =
        repository.updateReceiptItem(item)
}

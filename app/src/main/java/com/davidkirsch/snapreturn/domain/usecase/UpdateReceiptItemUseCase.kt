package com.davidkirsch.snapreturn.domain.usecase

import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import javax.inject.Inject

class UpdateReceiptItemUseCase @Inject constructor(
    private val repository: ReceiptRepository
) {
    suspend fun execute(item: ReceiptItem): Result<Unit> =
        repository.updateReceiptItem(item)
}

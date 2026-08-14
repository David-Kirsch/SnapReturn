package com.snapreturn.app.domain.usecase

import com.snapreturn.app.data.repository.ReceiptRepository
import com.snapreturn.app.domain.model.ReceiptItem
import javax.inject.Inject

class UpdateReceiptItemUseCase @Inject constructor(
    private val repository: ReceiptRepository
) {
    suspend fun execute(item: ReceiptItem): Result<Unit> =
        repository.updateReceiptItem(item)
}

package com.davidkirsch.snapreturn.domain.usecase

import android.util.Log
import com.davidkirsch.snapreturn.data.repository.FirestoreRepository
import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Use case to synchronize cloud receipts from Firestore to the local database.
 * This is used to restore data after a fresh login or on a new device.
 */
class SyncCloudReceiptsUseCase @Inject constructor(
    private val firestoreRepository: FirestoreRepository,
    private val localRepository: ReceiptRepository
) {
    suspend fun execute(): Result<Int> {
        return try {
            // 1. Fetch all receipts from the cloud
            val cloudReceipts = firestoreRepository.getReceipts()
            if (cloudReceipts.isEmpty()) {
                return Result.success(0)
            }

            // 2. Fetch existing local receipts to avoid duplicates
            // We use the ID to check for existence
            val localReceipts = localRepository.getAllReceipts().first()
            val localIds = localReceipts.map { it.id }.toSet()

            // 3. Identify missing receipts
            val missingReceipts = cloudReceipts.filter { it.id !in localIds }

            if (missingReceipts.isEmpty()) {
                return Result.success(0)
            }

            Log.d("SyncCloudReceipts", "Found ${missingReceipts.size} missing receipts in cloud. Restoring...")

            // 4. Batch insert into local database
            var restoreCount = 0
            for (receipt in missingReceipts) {
                // Use the existing scanReceipt overload that takes a full Receipt object
                val result = localRepository.scanReceipt(receipt)
                if (result.isSuccess) {
                    restoreCount++
                }
            }

            Log.d("SyncCloudReceipts", "Successfully restored $restoreCount receipts to local storage.")
            Result.success(restoreCount)
        } catch (e: Exception) {
            Log.e("SyncCloudReceipts", "Failed to sync cloud receipts", e)
            Result.failure(e)
        }
    }
}

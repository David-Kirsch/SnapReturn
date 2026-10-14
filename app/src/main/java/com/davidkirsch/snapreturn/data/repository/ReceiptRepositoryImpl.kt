package com.davidkirsch.snapreturn.data.repository

import android.graphics.Bitmap
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.data.local.dao.ReceiptDao
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.domain.model.PriceDropSavingsEvent
import com.davidkirsch.snapreturn.data.local.entities.PriceDropSavingsEventEntity
import com.davidkirsch.snapreturn.presentation.utils.ReceiptImageManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ReceiptRepositoryImpl @Inject constructor(
    private val receiptDao: ReceiptDao,
    private val geminiParser: GeminiReceiptParser,
    private val imageManager: ReceiptImageManager,
    private val firestoreRepository: FirestoreRepository,
    private val storageRepository: StorageRepository
) : ReceiptRepository {

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Updated to take a List of Bitmaps and invoke parseReceiptImage
    override suspend fun scanReceipt(bitmaps: List<Bitmap>): Result<Receipt> = withContext(Dispatchers.IO) {
        try {
            // Parse receipt images directly using Gemini Vision
            val receipt = geminiParser.parseReceiptImage(bitmaps)

            // Save to local database
            val receiptEntity = receipt.toEntity()
            val receiptId = receiptDao.insertReceipt(receiptEntity)

            // Save items and get their IDs
            val itemEntities = receipt.items.map { it.toEntity(receiptId) }
            val itemIds = if (itemEntities.isNotEmpty()) {
                receiptDao.insertReceiptItems(itemEntities)
            } else {
                emptyList()
            }

            // Return the receipt with items updated to have their database IDs
            val itemsWithIds = receipt.items.zip(itemIds).map { (item, id) ->
                item.copy(id = id.toString())
            }

            Result.success(receipt.copy(id = receiptId.toString(), items = itemsWithIds))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Overload for when Receipt object is already parsed.
     * Reconciles items to handle deletions within a receipt.
     */
    override suspend fun scanReceipt(receipt: Receipt): Result<Receipt> = withContext(Dispatchers.IO) {
        try {
            val receiptIdFromModel = receipt.id.toLongOrNull() ?: 0L
            val receiptEntity = receipt.toEntity()
            
            val existingLocalItems = if (receiptIdFromModel != 0L) {
                receiptDao.getItemsByReceiptId(receiptIdFromModel).first()
            } else {
                emptyList()
            }

            // 1. If this is an existing receipt, identify items to be removed
            if (receiptIdFromModel != 0L) {
                val incomingItemIds = receipt.items.mapNotNull { it.id.toLongOrNull() }.filter { it != 0L }.toSet()
                
                for (existingItem in existingLocalItems) {
                    if (!incomingItemIds.contains(existingItem.id)) {
                        android.util.Log.d("ReceiptRepo", "Reconciliation: Deleting orphaned item ${existingItem.id} from receipt $receiptIdFromModel")
                        receiptDao.deleteReceiptItem(existingItem)
                    }
                }
            }

            val localById = existingLocalItems.associateBy { it.id }
            val localByName = existingLocalItems.associateBy { it.itemName.trim().lowercase() }

            // 2. Perform atomic upsert of receipt and its items, preserving local calendarEventId and unexpired price tracking
            val itemEntities = receipt.items.map { item ->
                val entity = item.toEntity(receiptEntity.id)
                val localMatch = localById[entity.id] ?: localByName[entity.itemName.trim().lowercase()]
                val preservedCalendarEventId = item.calendarEventId 
                    ?: entity.calendarEventId 
                    ?: localMatch?.calendarEventId

                val preservedPriceTrackingUntil = item.priceTrackingUntil
                    ?: entity.priceTrackingUntil
                    ?: localMatch?.priceTrackingUntil?.takeIf { it > System.currentTimeMillis() }

                val preservedPriceTrackingActive = if (item.priceTrackingUntil != null) {
                    item.priceTrackingActive
                } else if (localMatch?.priceTrackingUntil != null && localMatch.priceTrackingUntil > System.currentTimeMillis()) {
                    true
                } else {
                    entity.priceTrackingActive
                }

                entity.copy(
                    calendarEventId = preservedCalendarEventId,
                    priceTrackingUntil = preservedPriceTrackingUntil,
                    priceTrackingActive = preservedPriceTrackingActive
                )
            }
            val receiptId = receiptDao.upsertReceiptWithItems(receiptEntity, itemEntities)

            // 3. Re-fetch the saved receipt to return it with all generated IDs correctly populated
            val savedEntity = receiptDao.getReceiptById(receiptId).first()
            val savedItems = receiptDao.getItemsByReceiptId(receiptId).first()
            
            if (savedEntity != null) {
                Result.success(savedEntity.toDomainModel().copy(
                    items = savedItems.map { it.toDomainModel() }
                ))
            } else {
                Result.failure(Exception("Failed to retrieve saved receipt"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getReceiptById(receiptId: Long): Flow<Receipt?> =
        receiptDao.getReceiptById(receiptId).map { entity ->
            if (entity == null) return@map null
            val items = receiptDao.getItemsByReceiptId(entity.id).first().map { it.toDomainModel() }
            entity.toDomainModel().copy(items = items)
        }

    override suspend fun getItemById(itemId: Long): ReceiptItem? = withContext(Dispatchers.IO) {
        receiptDao.getReceiptItemById(itemId).firstOrNull()?.toDomainModel()
    }

    override fun getAllReceipts(): Flow<List<Receipt>> =
        receiptDao.getAllReceipts().map { entities ->
            entities.map { it.toDomainModel() }
        }

    override fun getAllReceiptsWithItems(): Flow<List<Receipt>> =
        receiptDao.getAllReceipts().map { entities ->
            entities.map { entity ->
                val items = receiptDao.getItemsByReceiptId(entity.id).first().map { it.toDomainModel() }
                entity.toDomainModel().copy(items = items)
            }
        }

    override suspend fun updateReceipt(receipt: Receipt): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val entity = receipt.toEntity()
            receiptDao.updateReceipt(entity)
            
            // NON-BLOCKING CLOUD SYNC
            repositoryScope.launch {
                try {
                    firestoreRepository.saveReceipt(receipt)
                } catch (e: Exception) {
                    android.util.Log.e("ReceiptRepo", "Cloud sync failed on updateReceipt", e)
                }
            }
            
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun searchProducts(query: String, merchant: String, brand: String?, receiptId: String?): Result<List<GeminiReceiptParser.ProductSearchResult>> = withContext(Dispatchers.IO) {
        try {
            val results = geminiParser.searchProducts(query, merchant, brand, receiptId = receiptId)
            Result.success(results)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun correctAndEnrichItem(itemId: Long, productId: String, stockImageUrl: String?, productTitle: String?, productBrand: String?): Result<ReceiptItem> = withContext(Dispatchers.IO) {
        try {
            val itemEntity = receiptDao.getReceiptItemById(itemId).firstOrNull()
                ?: return@withContext Result.failure(Exception("Item not found"))
            val domainItem = itemEntity.toDomainModel()

            val updatedItem = domainItem.copy(
                productId = productId,
                itemName = if (!productTitle.isNullOrBlank()) productTitle else domainItem.itemName,
                brand = productBrand,
                stockImageUrl = stockImageUrl ?: domainItem.stockImageUrl,
                imageUri = domainItem.imageUri,
                marketListings = emptyList(),
                lastAlertedPrice = null,
                lastAlertedMerchant = null,
                lastAlertedUrl = null,
                lastAlertedListingsJson = null,
                isCorrected = true,
                // The user picked (or confirmed) this exact product -- the scan matcher's
                // suggestion, if any, is settled.
                matchStatus = "confirmed",
                pendingMatchJson = null
            )
            updateReceiptItem(updatedItem)

            // Sync to Firestore synchronously (rather than relying on the non-blocking
            // sync inside updateReceiptItem) so that a follow-up price check - which reads
            // productId directly from Firestore - is guaranteed to see the NEW product id.
            val receiptIdLong = updatedItem.receiptId.toLongOrNull() ?: 0L
            syncReceiptToCloud(receiptIdLong)

            Result.success(updatedItem)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateReceiptItem(item: ReceiptItem): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val receiptIdLong = item.receiptId.toLongOrNull() ?: 0L
            val sanitizedItem = if (!item.isReturned && item.category == "Returned Items") {
                val restoredCategory = if (!item.originalCategory.isNullOrBlank() && item.originalCategory != "Returned Items") {
                    item.originalCategory
                } else {
                    "Other"
                }
                item.copy(category = restoredCategory, originalCategory = null)
            } else {
                item
            }
            val entity = sanitizedItem.toEntity(receiptIdLong)
            receiptDao.updateReceiptItem(entity)
            
            // Update parent receipt timestamp to trigger sync on other devices
            receiptDao.updateReceiptTimestamp(receiptIdLong, System.currentTimeMillis())
            
            // NON-BLOCKING CLOUD SYNC
            repositoryScope.launch {
                syncReceiptToCloud(receiptIdLong)
            }
            
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateReceiptItems(items: List<ReceiptItem>): Result<Unit> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext Result.success(Unit)
        try {
            val sanitizedItems = items.map { item ->
                if (!item.isReturned && item.category == "Returned Items") {
                    val restoredCategory = if (!item.originalCategory.isNullOrBlank() && item.originalCategory != "Returned Items") {
                        item.originalCategory
                    } else {
                        "Other"
                    }
                    item.copy(category = restoredCategory, originalCategory = null)
                } else {
                    item
                }
            }
            val entities = sanitizedItems.map { it.toEntity(it.receiptId.toLongOrNull() ?: 0L) }
            receiptDao.updateReceiptItems(entities)

            // Sync all affected receipts to cloud
            val receiptIds = items.map { it.receiptId.toLongOrNull() ?: 0L }.distinct()
            val now = System.currentTimeMillis()
            receiptIds.forEach { receiptId ->
                receiptDao.updateReceiptTimestamp(receiptId, now)
            }

            repositoryScope.launch {
                receiptIds.forEach { syncReceiptToCloud(it) }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteReceipt(receiptId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val entity = receiptDao.getReceiptById(receiptId).firstOrNull()
            if (entity != null) {
                receiptDao.deleteReceipt(entity)
                // Sync to cloud
                try {
                    firestoreRepository.deleteReceipt(receiptId.toString())
                } catch (e: Exception) {
                    android.util.Log.e("ReceiptRepo", "Cloud deletion failed", e)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteReceiptItem(itemId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // 1. Get the item first to check for imageUri and parent receipt
            val entity = receiptDao.getReceiptItemById(itemId).firstOrNull()
            if (entity != null) {
                val uri = entity.imageUri
                val receiptId = entity.receiptId
                
                // 2. Delete from database
                receiptDao.deleteReceiptItem(entity)
                
                // 3. Cleanup parent receipt if no items left or sync update
                val remainingItemsCount = receiptDao.getItemCountByReceiptId(receiptId)
                if (remainingItemsCount == 0) {
                    receiptDao.getReceiptById(receiptId).firstOrNull()?.let { receipt ->
                        receiptDao.deleteReceipt(receipt)
                        // Trigger cloud deletion for the parent receipt
                        try {
                            firestoreRepository.deleteReceipt(receiptId.toString())
                        } catch (e: Exception) {
                            android.util.Log.e("ReceiptRepo", "Failed to delete from cloud: ${e.message}")
                        }
                    }
                } else {
                    // CRITICAL: If there are still items left, we MUST update Firestore 
                    // to remove the deleted item from the cloud version.
                    receiptDao.updateReceiptTimestamp(receiptId, System.currentTimeMillis())
                    repositoryScope.launch {
                        syncReceiptToCloud(receiptId)
                    }
                }
                
                // 4. If there was an image, check if it's still used by other items
                if (uri != null) {
                    val count = receiptDao.countItemsWithImageUri(uri)
                    if (count == 0) {
                        if (uri.startsWith("http")) {
                            // Delete from Firebase Storage
                            try {
                                storageRepository.deleteImage(uri)
                            } catch (e: Exception) {
                                android.util.Log.e("ReceiptRepo", "Failed to delete from storage: ${e.message}")
                            }
                        } else {
                            // Delete local file
                            imageManager.deleteReceiptImage(uri)
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markItemAsReturned(receiptId: Long, itemId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val entity = receiptDao.getReceiptItemById(itemId).firstOrNull()
            if (entity != null) {
                val origCat = if (entity.category != "Returned Items") {
                    entity.category
                } else {
                    entity.originalCategory?.takeIf { it != "Returned Items" } ?: "Other"
                }
                val updated = entity.copy(
                    isReturned = true,
                    returnedAt = System.currentTimeMillis(),
                    originalCategory = origCat,
                    category = "Returned Items",
                    calendarEventId = null,
                    updatedAt = System.currentTimeMillis()
                )
                receiptDao.updateReceiptItem(updated)
                
                // Update parent receipt timestamp to trigger sync on other devices
                receiptDao.updateReceiptTimestamp(receiptId, System.currentTimeMillis())

                // NON-BLOCKING CLOUD SYNC
                repositoryScope.launch {
                    syncReceiptToCloud(receiptId)
                }
                Result.success(Unit)
            } else {
                Result.failure(Exception("Item with ID $itemId not found"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markItemAsReturned(itemId: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val entity = receiptDao.getReceiptItemById(itemId).firstOrNull()
                if (entity != null) {
                    val origCat = if (entity.category != "Returned Items") {
                        entity.category
                    } else {
                        entity.originalCategory?.takeIf { it != "Returned Items" } ?: "Other"
                    }
                    val updated = entity.copy(
                        isReturned = true,
                        returnedAt = System.currentTimeMillis(),
                        originalCategory = origCat,
                        category = "Returned Items",
                        calendarEventId = null,
                        updatedAt = System.currentTimeMillis()
                    )
                    receiptDao.updateReceiptItem(updated)
                    
                    // Update parent receipt timestamp to trigger sync on other devices
                    receiptDao.updateReceiptTimestamp(entity.receiptId, System.currentTimeMillis())

                    // NON-BLOCKING CLOUD SYNC
                    repositoryScope.launch {
                        syncReceiptToCloud(entity.receiptId)
                    }
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("Item with ID $itemId not found"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override suspend fun unmarkItemAsReturned(itemId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val entity = receiptDao.getReceiptItemById(itemId).firstOrNull()
            if (entity != null) {
                val restoredCategory = if (!entity.originalCategory.isNullOrBlank() && entity.originalCategory != "Returned Items") {
                    entity.originalCategory
                } else if (entity.category != "Returned Items") {
                    entity.category
                } else {
                    "Other"
                }
                val updated = entity.copy(
                    isReturned = false,
                    returnedAt = null,
                    category = restoredCategory,
                    originalCategory = null,
                    updatedAt = System.currentTimeMillis()
                )
                receiptDao.updateReceiptItem(updated)

                // Update parent receipt timestamp to trigger sync on other devices
                receiptDao.updateReceiptTimestamp(entity.receiptId, System.currentTimeMillis())

                // NON-BLOCKING CLOUD SYNC
                repositoryScope.launch {
                    syncReceiptToCloud(entity.receiptId)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getUpcomingItems(): Flow<List<ReceiptItem>> {
        // Use start of today (midnight) for date comparison, not current time
        val todayStartMs = java.time.LocalDate.now()
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        return receiptDao.getUpcomingItems(todayStartMs).map { entities ->
            entities.map { it.toDomainModel() }
        }
    }

    override fun getAllUnreturnedItems(): Flow<List<ReceiptItem>> =
        receiptDao.getAllUnreturnedItems().map { entities ->
            entities.map { it.toDomainModel() }
        }

    override fun getAllItems(): Flow<List<ReceiptItem>> =
        receiptDao.getAllItems().map { entities ->
            entities.map { it.toDomainModel() }
        }

    override fun getUpcomingItems(targetDateMillis: Long): Flow<List<ReceiptItem>> =
        receiptDao.getUpcomingItems(targetDateMillis).map { entities ->
            entities.map { it.toDomainModel() }
        }

    override suspend fun getItemsExpiringBetween(startMs: Long, endMs: Long): List<ReceiptItem> =
        withContext(Dispatchers.IO) {
            receiptDao.getItemsExpiringBetween(startMs, endMs).map { it.toDomainModel() }
        }

    override suspend fun getItemsWithWarrantyExpiringBetween(startMs: Long, endMs: Long): List<ReceiptItem> =
        withContext(Dispatchers.IO) {
            receiptDao.getItemsWithWarrantyExpiringBetween(startMs, endMs).map { it.toDomainModel() }
        }

    override suspend fun markWarrantyReminderSent(itemIds: List<String>): Unit =
        withContext(Dispatchers.IO) {
            val ids = itemIds.mapNotNull { it.toLongOrNull() }
            if (ids.isNotEmpty()) {
                receiptDao.markWarrantyReminderSent(ids)
            }
        }

    override fun getExpiredItems(): Flow<List<ReceiptItem>> {
        // Use start of today (midnight) for date comparison, not current time
        val todayStartMs = java.time.LocalDate.now()
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        return receiptDao.getExpiredItems(todayStartMs).map { entities ->
            entities.map { it.toDomainModel() }
        }
    }

    override fun getReceiptCount(): Flow<Int> =
        receiptDao.getReceiptCount()

    override fun getItemCount(): Flow<Int> =
        receiptDao.getItemCount()

    override suspend fun clearAllReceipts(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            receiptDao.clearAllLocalData()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ===== Price Drop Savings Events (Insights screen history) =====

    override suspend fun logPriceDropSavingsEvent(event: PriceDropSavingsEvent) = withContext(Dispatchers.IO) {
        receiptDao.insertPriceDropSavingsEvent(event.toEntity())
        Unit
    }

    override fun getAllPriceDropSavingsEvents(): Flow<List<PriceDropSavingsEvent>> =
        receiptDao.getAllPriceDropSavingsEvents().map { entities ->
            entities.map { it.toDomainModel() }
        }

    override suspend fun getLatestPriceDropSavingsEventForItem(itemId: Long): PriceDropSavingsEvent? =
        withContext(Dispatchers.IO) {
            receiptDao.getLatestPriceDropSavingsEventForItem(itemId)?.toDomainModel()
        }

    /**
     * Reconstructs a full Receipt object from Room and saves it to Firestore.
     */
    private suspend fun syncReceiptToCloud(receiptId: Long) {
        try {
            val receiptEntity = receiptDao.getReceiptById(receiptId).firstOrNull() ?: return
            val itemEntities = receiptDao.getItemsByReceiptId(receiptId).first()
            
            val receipt = receiptEntity.toDomainModel().copy(
                items = itemEntities.map { it.toDomainModel() }
            )
            
            firestoreRepository.saveReceipt(receipt)
            android.util.Log.i("ReceiptRepo", "Cloud sync successful for receipt: ${receipt.merchantName}")
        } catch (e: Exception) {
            android.util.Log.e("ReceiptRepo", "Cloud sync failed for receipt $receiptId", e)
        }
    }

    // Transformation helpers
    private fun Receipt.toEntity() =
        com.davidkirsch.snapreturn.data.local.entities.ReceiptEntity(
            // CRITICAL: Ensure we use the numeric ID if available, 
            // but don't overwrite it with a timestamp if the ID is just a String from Firestore.
            // We store the Firestore ID in the rawOcrText or similar if we need it, 
            // but for Room, we need to be careful with Long conversions.
            id = this.id.toLongOrNull() ?: 0L, // Use 0 to let autoGenerate handle it if not a Long
            merchantName = this.merchantName,
            merchantAddress = this.merchantAddress,
            purchaseDate = this.purchaseDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            totalAmount = this.totalAmount,
            imageUri = this.imageUri,
            barcodeValue = this.barcodeValue,
            barcodeFormat = this.barcodeFormat,
            rawOcrText = this.rawOcrText,
            isPurchaseDateFound = this.isPurchaseDateFound,
            returnPolicy = this.returnPolicy,
            merchantFaviconUrl = this.merchantFaviconUrl,
            paymentMethod = this.paymentMethod,
            currency = this.currency,
            createdAt = this.createdAt,
            updatedAt = this.updatedAt
        )

    private fun com.davidkirsch.snapreturn.data.local.entities.ReceiptEntity.toDomainModel() =
        Receipt(
            id = this.id.toString(),
            merchantName = this.merchantName,
            merchantAddress = this.merchantAddress,
            purchaseDateString = java.time.Instant.ofEpochMilli(this.purchaseDate).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString(),
            totalAmount = this.totalAmount,
            items = emptyList(),
            imageUri = this.imageUri,
            barcodeValue = this.barcodeValue,
            barcodeFormat = this.barcodeFormat,
            rawOcrText = this.rawOcrText,
            isPurchaseDateFound = this.isPurchaseDateFound,
            returnPolicy = this.returnPolicy,
            merchantFaviconUrl = this.merchantFaviconUrl,
            paymentMethod = this.paymentMethod,
            currency = this.currency,
            createdAt = this.createdAt,
            updatedAt = this.updatedAt
        )

    private fun ReceiptItem.toEntity(receiptId: Long) =
        com.davidkirsch.snapreturn.data.local.entities.ReceiptItemEntity(
            id = this.id.toLongOrNull() ?: 0,
            receiptId = receiptId,
            itemName = this.itemName,
            description = this.description,
            quantity = this.quantity,
            unitPrice = this.unitPrice,
            totalPrice = this.totalPrice,
            returnDeadlineDate = this.returnDeadlineDate?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli(),
            returnPolicyDays = this.returnPolicyDays,
            returnPolicySource = this.returnPolicySource,
            returnPolicySourceUrl = this.returnPolicySourceUrl,
            statutoryRightsSummary = this.statutoryRightsSummary,
            returnPolicyVerified = this.returnPolicyVerified,
            category = this.category,
            originalCategory = this.originalCategory,
            notes = this.notes,
            imageUri = this.imageUri,
            barcodeValue = this.barcodeValue,
            barcodeFormat = this.barcodeFormat,
            confidence = this.confidence,
            isDeadlineManuallyEdited = this.isDeadlineManuallyEdited,
            factualReturnDate = this.factualReturnDate,
            isCorrected = this.isCorrected,
            merchantName = this.merchantName,
            brand = this.brand,
            purchaseDate = this.purchaseDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            isReturned = this.isReturned,
            returnedAt = this.returnedAt,
            hasWarranty = this.hasWarranty,
            warrantyMonths = this.warrantyMonths,
            warrantyExpiryDate = this.warrantyExpiryDate?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli(),
            warrantyType = this.warrantyType,
            warrantyProviderName = this.warrantyProviderName,
            claimPortalUrl = this.claimPortalUrl,
            supportPhone = this.supportPhone,
            requiredForClaim = this.requiredForClaim,
            claimSteps = this.claimSteps,
            whatIsCovered = this.whatIsCovered,
            whatIsExcluded = this.whatIsExcluded,
            serialNumber = this.serialNumber,
            coverageLayers = this.coverageLayers,
            preferredPrimaryCoverageType = this.preferredPrimaryCoverageType,
            calendarEventId = this.calendarEventId,
            paymentMethod = this.paymentMethod,
            merchantFaviconUrl = this.merchantFaviconUrl,
            priceTrackingActive = this.priceTrackingActive,
            priceTrackingUntil = this.priceTrackingUntil,
            stockImageUrl = this.stockImageUrl,
            lastAlertedPrice = this.lastAlertedPrice,
            lastAlertedMerchant = this.lastAlertedMerchant,
            lastAlertedUrl = this.lastAlertedUrl,
            lastAlertedListingsJson = this.lastAlertedListingsJson,
            marketListings = this.marketListings ?: emptyList(),
            productId = this.productId,
            blacklistedProductIds = this.blacklistedProductIds,
            receiptLineText = this.receiptLineText,
            storeItemNumber = this.storeItemNumber,
            matchStatus = this.matchStatus,
            pendingMatchJson = this.pendingMatchJson,
            currency = this.currency,
            createdAt = this.createdAt,
            updatedAt = this.updatedAt
        )

    private fun com.davidkirsch.snapreturn.data.local.entities.ReceiptItemEntity.toDomainModel() =
        ReceiptItem(
            id = this.id.toString(),
            receiptId = this.receiptId.toString(),
            itemName = this.itemName,
            description = this.description,
            quantity = this.quantity,
            unitPrice = this.unitPrice,
            totalPrice = this.totalPrice,
            returnDeadlineDateString = this.returnDeadlineDate?.let {
                java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
            },
            returnPolicyDays = this.returnPolicyDays,
            returnPolicySource = this.returnPolicySource,
            returnPolicySourceUrl = this.returnPolicySourceUrl,
            statutoryRightsSummary = this.statutoryRightsSummary,
            returnPolicyVerified = this.returnPolicyVerified,
            category = if (!this.isReturned && this.category == "Returned Items") {
                if (!this.originalCategory.isNullOrBlank() && this.originalCategory != "Returned Items") {
                    this.originalCategory
                } else {
                    "Other"
                }
            } else {
                this.category
            },
            originalCategory = if (!this.isReturned) null else this.originalCategory,
            notes = this.notes,
            imageUri = this.imageUri,
            barcodeValue = this.barcodeValue,
            barcodeFormat = this.barcodeFormat,
            confidence = this.confidence,
            isDeadlineManuallyEdited = this.isDeadlineManuallyEdited,
            factualReturnDate = this.factualReturnDate,
            isCorrected = this.isCorrected,
            merchantName = this.merchantName,
            brand = this.brand,
            purchaseDateString = java.time.Instant.ofEpochMilli(this.purchaseDate).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString(),
            isReturned = this.isReturned,
            returnedAt = this.returnedAt,
            hasWarranty = this.hasWarranty,
            warrantyMonths = this.warrantyMonths,
            warrantyExpiryDateString = this.warrantyExpiryDate?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() },
            warrantyType = this.warrantyType,
            warrantyProviderName = this.warrantyProviderName,
            claimPortalUrl = this.claimPortalUrl,
            supportPhone = this.supportPhone,
            requiredForClaim = this.requiredForClaim,
            claimSteps = this.claimSteps,
            whatIsCovered = this.whatIsCovered,
            whatIsExcluded = this.whatIsExcluded,
            serialNumber = this.serialNumber,
            coverageLayers = this.coverageLayers,
            preferredPrimaryCoverageType = this.preferredPrimaryCoverageType,
            calendarEventId = this.calendarEventId,
            paymentMethod = this.paymentMethod,
            merchantFaviconUrl = this.merchantFaviconUrl,
            priceTrackingActive = this.priceTrackingActive,
            priceTrackingUntil = this.priceTrackingUntil,
            stockImageUrl = this.stockImageUrl,
            lastAlertedPrice = this.lastAlertedPrice,
            lastAlertedMerchant = this.lastAlertedMerchant,
            lastAlertedUrl = this.lastAlertedUrl,
            lastAlertedListingsJson = this.lastAlertedListingsJson,
            marketListings = this.marketListings ?: emptyList(),
            productId = this.productId,
            blacklistedProductIds = this.blacklistedProductIds,
            receiptLineText = this.receiptLineText,
            storeItemNumber = this.storeItemNumber,
            matchStatus = this.matchStatus,
            pendingMatchJson = this.pendingMatchJson,
            currency = this.currency,
            createdAt = this.createdAt,
            updatedAt = this.updatedAt
        )

    private fun PriceDropSavingsEvent.toEntity() = PriceDropSavingsEventEntity(
        id = this.id,
        itemId = this.itemId,
        itemName = this.itemName,
        merchantName = this.merchantName,
        category = this.category,
        originalPrice = this.originalPrice,
        newPrice = this.newPrice,
        amountSaved = this.amountSaved,
        currency = this.currency,
        detectedAt = this.detectedAt
    )

    private fun PriceDropSavingsEventEntity.toDomainModel() = PriceDropSavingsEvent(
        id = this.id,
        itemId = this.itemId,
        itemName = this.itemName,
        merchantName = this.merchantName,
        category = this.category,
        originalPrice = this.originalPrice,
        newPrice = this.newPrice,
        amountSaved = this.amountSaved,
        currency = this.currency,
        detectedAt = this.detectedAt
    )
}

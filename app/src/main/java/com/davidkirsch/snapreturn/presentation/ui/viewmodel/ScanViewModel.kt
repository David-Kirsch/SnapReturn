package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.data.repository.FirestoreRepository
import com.davidkirsch.snapreturn.data.repository.StorageRepository
import com.davidkirsch.snapreturn.data.repository.StorePolicyRepository
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.domain.usecase.ScanReceiptUseCase
import com.davidkirsch.snapreturn.domain.usecase.SaveReceiptWithSelectedItemsUseCase
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import com.davidkirsch.snapreturn.presentation.utils.ReceiptImageManager
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import java.time.LocalDate

sealed class ScanState {
    object Idle : ScanState()
    object CameraReady : ScanState()
    object ProcessingImage : ScanState()
    object ExtractingText : ScanState()
    object ParsingReceipt : ScanState()
    data class SelectItems(val receipt: Receipt) : ScanState()
    data class SavingItems(val message: String = "Saving selected items...") : ScanState()
    data class ScanSuccess(val receipt: Receipt) : ScanState()
    data class ScanError(val message: String) : ScanState()
}

/**
 * ScanViewModel - Manages the receipt scanning state machine
 * Coordinates CameraX capture, ML Kit OCR, Gemini parsing, and item selection
 */
@HiltViewModel
class ScanViewModel @Inject constructor(
    private val scanReceiptUseCase: ScanReceiptUseCase,
    private val saveReceiptUseCase: SaveReceiptWithSelectedItemsUseCase,
    private val imageManager: ReceiptImageManager,
    private val barcodeManager: BarcodeManager,
    private val receiptParser: GeminiReceiptParser,
    private val firestoreRepository: FirestoreRepository,
    private val storageRepository: StorageRepository,
    private val storePolicyRepository: StorePolicyRepository,
    private val analyticsManager: AnalyticsManager,
    val preferenceManager: com.davidkirsch.snapreturn.data.local.PreferenceManager,
    val rewardedAdManager: com.davidkirsch.snapreturn.presentation.utils.RewardedAdManager
) : ViewModel() {

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState

    private val _scannedBitmaps = MutableStateFlow<List<Bitmap>>(emptyList())
    val scannedBitmaps: StateFlow<List<Bitmap>> = _scannedBitmaps

    /**
     * Process captured images through OCR and Gemini pipeline
     * Shows item selection screen instead of auto-saving
     * @param bitmaps List of images from CameraX (supports multiple pages for long receipts)
     */
    fun processImages(bitmaps: List<Bitmap>) {
        _scannedBitmaps.value = bitmaps
        _scanState.value = ScanState.ProcessingImage

        viewModelScope.launch {
            try {
                _scanState.value = ScanState.ExtractingText

                // Stitch multiple bitmaps together for long receipts
                val combinedBitmap = imageManager.combineBitmaps(bitmaps) ?: bitmaps.first()
                val imageUri = imageManager.saveReceiptImage(combinedBitmap)

                // Try to extract barcode data from any of the images
                var barcodeData: Pair<String, String>? = null
                for (bitmap in bitmaps) {
                    barcodeData = barcodeManager.extractBarcode(bitmap)
                    if (barcodeData != null) break
                }

                val result = scanReceiptUseCase.execute(bitmaps)

                if (result.isSuccess) {
                    val receipt = result.getOrNull()!!
                    if (receipt.items.isEmpty()) {
                        android.util.Log.w("ScanViewModel", "Scan succeeded but no items were detected.")
                        analyticsManager.logReceiptScanned(success = false)
                        _scanState.value = ScanState.ScanError("No items were detected on this receipt. Please ensure the receipt is flat, well-lit, and try again.")
                    } else {
                        analyticsManager.logReceiptScanned(success = true, merchant = receipt.merchantName)
                        // Prioritize ML Kit barcode, fallback to Gemini's OCR extraction
                        val finalBarcodeValue = barcodeData?.first ?: receipt.barcodeValue
                        val finalBarcodeFormat = barcodeData?.second ?: receipt.barcodeFormat
                        
                        // Add image URI and finalized barcode data to the receipt object
                        val receiptWithDetails = receipt.copy(
                            imageUri = imageUri,
                            barcodeValue = finalBarcodeValue,
                            barcodeFormat = finalBarcodeFormat
                        )
                        _scanState.value = ScanState.SelectItems(receiptWithDetails)
                    }
                } else {
                    val throwable = result.exceptionOrNull()
                    val userFriendlyError = getUserFriendlyErrorMessage(throwable)
                    android.util.Log.e("ScanViewModel", "Scan failed: ${throwable?.message}", throwable)
                    analyticsManager.logReceiptScanned(success = false)
                    _scanState.value = ScanState.ScanError(userFriendlyError)
                }
            } catch (e: Exception) {
                val userFriendlyError = getUserFriendlyErrorMessage(e)
                android.util.Log.e("ScanViewModel", "Scan exception: ${e.message}", e)
                analyticsManager.logReceiptScanned(success = false)
                _scanState.value = ScanState.ScanError(userFriendlyError)
            }
        }
    }

    /**
     * Save receipt with only selected items
     * @param selectedItems List of selected and potentially modified items
     * @param merchantName Updated merchant name from user
     * @param purchaseDate Updated purchase date from user
     */
    fun confirmItemSelection(selectedItems: List<ReceiptItem>, merchantName: String, purchaseDate: LocalDate) {
        android.util.Log.d("ScanViewModel", "confirmItemSelection: purchaseDate=$purchaseDate")
        val currentState = _scanState.value
        if (currentState !is ScanState.SelectItems) return
        if (selectedItems.isEmpty()) {
            _scanState.value = ScanState.ScanError("Please select at least one item")
            return
        }

        _scanState.value = ScanState.SavingItems("Uploading receipt image...")
        viewModelScope.launch {
            try {
                // 1. Upload local image to Firebase Storage if it exists
                val localImageUri = currentState.receipt.imageUri
                val cloudImageUrl = if (localImageUri != null) {
                    val uploadResult = storageRepository.uploadReceiptImage(
                        android.net.Uri.parse(localImageUri),
                        "receipt_${System.currentTimeMillis()}"
                    )
                    uploadResult.getOrNull() ?: localImageUri // Fallback to local if upload fails (though better to handle error)
                } else {
                    null
                }

                // Fetch merchant domain for the merchant name
                val merchantDomain = receiptParser.findMerchantDomain(merchantName)
                val merchantFaviconUrl = merchantDomain?.let { domain ->
                    "https://www.google.com/s2/favicons?domain=$domain&sz=128"
                }

                _scanState.value = ScanState.SavingItems("Fetching return policies...")

                // Return-policy lookups are cached server-side per (merchant, category)
                // -- item name doesn't affect that cache key. When a receipt has multiple
                // items from the same merchant in the same category (e.g. two color
                // variants of the same product), firing one independent live call per item
                // wastes API calls, and two near-simultaneous calls for the identical
                // underlying question aren't perfectly deterministic -- they can come back
                // with different answers. Share one in-flight lookup per distinct category
                // so every item in that group gets the same answer.
                val policyDeferredByCategory = selectedItems
                    .filter { !it.factualReturnDate }
                    .groupBy { it.category }
                    .mapValues { (category, itemsInCategory) ->
                        async {
                            receiptParser.findReturnPolicy(itemsInCategory.first().itemName, merchantName, category)
                        }
                    }

                // 2. Call Google Search for each item's return policy in parallel ONLY if not already found in initial scan
                val itemsWithSearchPolicies = selectedItems.map { item ->
                    async {
                        val baseItemFavicon = merchantFaviconUrl ?: item.merchantFaviconUrl
                        // Ensure all items inherit the receipt's global metadata (image, barcode, merchant favicon)
                        val baseItem = item.copy(
                            merchantName = merchantName,
                            purchaseDateString = purchaseDate.toString(),
                            imageUri = cloudImageUrl,
                            barcodeValue = currentState.receipt.barcodeValue,
                            barcodeFormat = currentState.receipt.barcodeFormat,
                            merchantFaviconUrl = baseItemFavicon
                        )

                        val policyResult = if (!item.factualReturnDate) {
                            policyDeferredByCategory.getValue(item.category).await()
                        } else null

                        if (item.factualReturnDate) {
                            // Return policy was already explicitly printed on the receipt and extracted
                            baseItem.copy(
                                returnPolicySource = "receipt",
                                returnPolicySourceUrl = null,
                                returnDeadlineDateString = item.returnPolicyDays?.let { purchaseDate.plusDays(it.toLong()).toString() },
                                // Ensure warranty expiry is also relative to purchase date if manually adjusted duration
                                warrantyExpiryDateString = if (item.hasWarranty) purchaseDate.plusMonths(item.warrantyMonths.toLong()).toString() else null
                            )
                        } else {
                            // No policy found on receipt, perform follow-up AI search
                            val aiReturnDays = policyResult?.returnDays
                            // The AI lookup deliberately returns no days when it can't verify a
                            // source page (better blank than wrong). Fall back to our curated,
                            // offline store policy list so a well-known retailer still gets a
                            // return date, clearly marked as an estimate rather than verified.
                            val localFallback = if (aiReturnDays == null) {
                                storePolicyRepository.findPolicyForMerchant(merchantName)
                            } else null
                            val returnDays = aiReturnDays ?: localFallback?.returnWindowDays
                            val deadlineString = returnDays?.let { purchaseDate.plusDays(it.toLong()).toString() }
                            val usedLocalFallback = aiReturnDays == null && localFallback != null
                            baseItem.copy(
                                returnPolicyDays = returnDays,
                                returnDeadlineDateString = deadlineString,
                                returnPolicySource = if (usedLocalFallback) "local_estimate" else policyResult?.policySource,
                                returnPolicySourceUrl = if (aiReturnDays != null) policyResult?.sourceUrl else null,
                                statutoryRightsSummary = policyResult?.statutoryRightsSummary,
                                returnPolicyVerified = policyResult?.verified ?: false,
                                notes = policyResult?.notes ?: baseItem.notes,
                                confidence = if (usedLocalFallback) "estimated" else policyResult?.confidence,
                                // Ensure warranty expiry is also relative to purchase date
                                warrantyExpiryDateString = if (item.hasWarranty) purchaseDate.plusMonths(item.warrantyMonths.toLong()).toString() else null
                            )
                        }
                    }
                }.awaitAll()

                val finalFavicon = merchantFaviconUrl 
                    ?: itemsWithSearchPolicies.firstOrNull { it.merchantFaviconUrl != null }?.merchantFaviconUrl

                // 3. Update receipt with edited merchant name, purchase date and selected items
                val updatedReceipt = currentState.receipt.copy(
                    merchantName = merchantName,
                    purchaseDateString = purchaseDate.toString(),
                    imageUri = cloudImageUrl,
                    items = itemsWithSearchPolicies,
                    merchantFaviconUrl = finalFavicon
                )

                // Pass empty set since we already filtered items
                val result = saveReceiptUseCase.execute(updatedReceipt, emptySet())
                if (result.isSuccess) {
                    val saved = result.getOrNull()!!
                    
                    val firstItem = saved.items.firstOrNull()
                    if (firstItem != null) {
                        preferenceManager.temporaryPriceTrackingItemName = firstItem.itemName
                        preferenceManager.temporaryPriceTrackingItemId = firstItem.id
                        preferenceManager.temporaryPriceTrackingReceiptId = saved.id
                    }

                    // Also sync to Cloud Firestore
                    viewModelScope.launch {
                        try {
                            firestoreRepository.saveReceipt(saved)
                            val maxTempExpiry = saved.items.mapNotNull { it.priceTrackingUntil }.maxOrNull()
                            if (maxTempExpiry != null) {
                                firestoreRepository.updateUserTemporaryPriceTracking(maxTempExpiry)
                            }

                            // Trigger instant price drop check on initial save ONLY for PRO users or items with active temporary tracking
                            val isProUser = preferenceManager.subscriptionTier == com.davidkirsch.snapreturn.domain.model.SubscriptionTier.PRO
                            saved.items.forEach { item ->
                                val hasTempTracking = item.priceTrackingActive && item.priceTrackingUntil != null && item.priceTrackingUntil > System.currentTimeMillis()
                                if (isProUser || hasTempTracking) {
                                    receiptParser.checkSingleProductPrice(saved.id, item.id)
                                }
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("ScanViewModel", "Failed to sync to cloud: ${e.message}")
                        }
                    }
                    
                    android.util.Log.d("ScanViewModel", "Successfully saved receipt with ${saved.items.size} items. Transitioning to success.")
                    _scanState.value = ScanState.ScanSuccess(saved)
                } else {
                    val throwable = result.exceptionOrNull()
                    val userFriendlyError = getUserFriendlyErrorMessage(throwable)
                    android.util.Log.e("ScanViewModel", "Save failed: ${throwable?.message}", throwable)
                    _scanState.value = ScanState.ScanError(userFriendlyError)
                }
            } catch (e: Exception) {
                val userFriendlyError = getUserFriendlyErrorMessage(e)
                android.util.Log.e("ScanViewModel", "Save exception: ${e.message}", e)
                _scanState.value = ScanState.ScanError(userFriendlyError)
            }
        }
    }

    private fun getUserFriendlyErrorMessage(throwable: Throwable?): String {
        val message = throwable?.message?.lowercase() ?: ""
        return when {
            message.contains("unknownhost") || message.contains("sockettimeout") || message.contains("timeout") || message.contains("network") || message.contains("connect") ->
                "Network connection issue. Please check your internet connection and try again."
            message.contains("json") || message.contains("parse") || message.contains("deserialize") || message.contains("syntax") ->
                "We had trouble reading the text on this receipt. Please try taking a clearer photo with good lighting."
            message.contains("gemini") || message.contains("api") || message.contains("quota") || message.contains("rate") || message.contains("500") || message.contains("503") ->
                "Our AI scanning service is temporarily busy. Please try again in a moment."
            message.contains("image") || message.contains("bitmap") || message.contains("decode") || message.contains("null") ->
                "We couldn't process this image. Please try taking another photo or choosing one from your gallery."
            else ->
                "We couldn't process this receipt. Please ensure the receipt is flat, well-lit, and try again."
        }
    }

    /**
     * Cancel item selection and go back to camera
     */
    fun cancelItemSelection() {
        _scanState.value = ScanState.Idle
    }

    /**
     * Reset scanner to idle state for another scan
     */
    fun reset() {
        _scanState.value = ScanState.Idle
        _scannedBitmaps.value = emptyList()
    }

    /**
     * Set explicit error state
     */
    fun setError(message: String) {
        _scanState.value = ScanState.ScanError(message)
    }

    /**
     * Dismiss error and return to idle
     */
    fun dismissError() {
        if (_scanState.value is ScanState.ScanError) {
            _scanState.value = ScanState.Idle
        }
    }

    /**
     * Mark camera as ready for capture
     */
    fun onCameraReady() {
        if (_scanState.value == ScanState.Idle) {
            _scanState.value = ScanState.CameraReady
        }
    }
}

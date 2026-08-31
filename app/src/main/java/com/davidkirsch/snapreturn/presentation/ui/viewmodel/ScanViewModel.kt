package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.data.repository.FirestoreRepository
import com.davidkirsch.snapreturn.data.repository.StorageRepository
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
    private val analyticsManager: AnalyticsManager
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
                } else {
                    val error = result.exceptionOrNull()?.message ?: "Unknown error"
                    analyticsManager.logReceiptScanned(success = false)
                    _scanState.value = ScanState.ScanError(error)
                }
            } catch (e: Exception) {
                analyticsManager.logReceiptScanned(success = false)
                _scanState.value = ScanState.ScanError(e.message ?: "Failed to process image")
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

                _scanState.value = ScanState.SavingItems("Fetching return policies...")

                // 2. Call Google Search for each item's return policy in parallel ONLY if not already found in initial scan
                val itemsWithSearchPolicies = selectedItems.map { item ->
                    async {
                        // Ensure all items inherit the receipt's global metadata (image, barcode)
                        val baseItem = item.copy(
                            merchantName = merchantName,
                            purchaseDateString = purchaseDate.toString(),
                            imageUri = cloudImageUrl,
                            barcodeValue = currentState.receipt.barcodeValue,
                            barcodeFormat = currentState.receipt.barcodeFormat
                        )

                        // Always attempt to fetch favicon/domain if we don't have one yet
                        val policyResult = if (!item.factualReturnDate || item.merchantFaviconUrl == null) {
                            receiptParser.findReturnPolicy(item.itemName, merchantName)
                        } else null

                        if (item.factualReturnDate) {
                            // Return policy was already explicitly printed on the receipt and extracted
                            val faviconUrl = policyResult?.domain?.let { domain ->
                                "https://www.google.com/s2/favicons?domain=$domain&sz=128"
                            }
                            baseItem.copy(
                                returnDeadlineDateString = purchaseDate.plusDays(item.returnPolicyDays.toLong()).toString(),
                                merchantFaviconUrl = faviconUrl ?: item.merchantFaviconUrl,
                                // Ensure warranty expiry is also relative to purchase date if manually adjusted duration
                                warrantyExpiryDateString = if (item.hasWarranty) purchaseDate.plusMonths(item.warrantyMonths.toLong()).toString() else null
                            )
                        } else {
                            // No policy found on receipt, perform follow-up AI search
                            val returnDays = policyResult?.returnDays ?: 30
                            val faviconUrl = policyResult?.domain?.let { domain ->
                                "https://www.google.com/s2/favicons?domain=$domain&sz=128"
                            }
                            baseItem.copy(
                                returnPolicyDays = returnDays,
                                returnDeadlineDateString = purchaseDate.plusDays(returnDays.toLong()).toString(),
                                notes = policyResult?.notes,
                                confidence = policyResult?.confidence,
                                merchantFaviconUrl = faviconUrl,
                                // Ensure warranty expiry is also relative to purchase date
                                warrantyExpiryDateString = if (item.hasWarranty) purchaseDate.plusMonths(item.warrantyMonths.toLong()).toString() else null
                            )
                        }
                    }
                }.awaitAll()

                val firstFavicon = itemsWithSearchPolicies.firstOrNull { it.merchantFaviconUrl != null }?.merchantFaviconUrl

                // 3. Update receipt with edited merchant name, purchase date and selected items
                val updatedReceipt = currentState.receipt.copy(
                    merchantName = merchantName,
                    purchaseDateString = purchaseDate.toString(),
                    imageUri = cloudImageUrl,
                    items = itemsWithSearchPolicies,
                    merchantFaviconUrl = firstFavicon
                )

                // Pass empty set since we already filtered items
                val result = saveReceiptUseCase.execute(updatedReceipt, emptySet())
                if (result.isSuccess) {
                    val saved = result.getOrNull()!!
                    
                    // Also sync to Cloud Firestore
                    viewModelScope.launch {
                        try {
                            firestoreRepository.saveReceipt(saved)
                        } catch (e: Exception) {
                            android.util.Log.e("ScanViewModel", "Failed to sync to cloud: ${e.message}")
                        }
                    }
                    
                    android.util.Log.d("ScanViewModel", "Successfully saved receipt with ${saved.items.size} items. Transitioning to success.")
                    _scanState.value = ScanState.ScanSuccess(saved)
                } else {
                    _scanState.value = ScanState.ScanError("Failed to save selected items")
                }
            } catch (e: Exception) {
                _scanState.value = ScanState.ScanError(e.message ?: "Failed to save items")
            }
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

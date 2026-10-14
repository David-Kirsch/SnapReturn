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
    fun processImages(bitmaps: List<Bitmap>, method: String = METHOD_CAMERA) {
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
                        analyticsManager.logReceiptScanned(success = false, method = method)
                        _scanState.value = ScanState.ScanError("No items were detected on this receipt. Please ensure the receipt is flat, well-lit, and try again.")
                    } else {
                        analyticsManager.logReceiptScanned(success = true, merchant = receipt.merchantName, method = method)
                        preferenceManager.incrementScanCount()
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
                    analyticsManager.logReceiptScanned(success = false, method = method)
                    _scanState.value = ScanState.ScanError(userFriendlyError)
                }
            } catch (e: Exception) {
                val userFriendlyError = getUserFriendlyErrorMessage(e)
                android.util.Log.e("ScanViewModel", "Scan exception: ${e.message}", e)
                analyticsManager.logReceiptScanned(success = false, method = method)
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

                _scanState.value = ScanState.SavingItems("Fetching return policies & warranty info...")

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

                // Manufacturer warranty lookups -- moved here from ScanReceiptUseCase so
                // they only fire for items the user actually selected, mirroring the
                // return-policy lookups above (which already worked this way). Previously
                // this ran for every parsed item immediately after scanning, before the
                // user had even seen the item-selection screen -- wasting a live
                // Gemini/DataForSEO call (and adding latency to the "processing" spinner)
                // for anything they didn't end up keeping.
                val durableCategories = listOf("Electronics", "Home", "Jewelry", "Accessories")

                data class WarrantyLookupKey(
                    val brandOrMerchant: String,
                    val category: String,
                    val itemName: String
                )

                // A manufacturer's warranty essentially never varies by color or size,
                // so two variants of the same product (e.g. "Breliio Storm - Steel Gray"
                // and "Breliio Storm - Eclipse Black") should share one lookup rather
                // than each firing (and paying for) its own live call. Mirrors the
                // backend's stripVariantSuffix (see index.js) -- handles both a trailing
                // parenthetical ("Product (Eclipse Black)") and a trailing " - Qualifier"
                // / " \u2013 Qualifier" / " \u2014 Qualifier" (real item names use the
                // dash format). A qualifier naming the item's condition (refurbished,
                // open box, ...) is left alone rather than collapsed, since that changes
                // what warranty applies, not just the color/size.
                val conditionQualifiers = listOf(
                    "refurbished", "open box", "open-box", "renewed",
                    "certified refurbished", "used", "pre-owned"
                )
                fun baseItemName(name: String): String {
                    val trimmed = name.replace(Regex("[\\s.,]+$"), "").trim()
                    val match = Regex("^(.+?)\\s*\\([^)]*\\)$").find(trimmed)
                        ?: Regex("^(.+?)\\s+[-\\u2013\\u2014]\\s+([^-\\u2013\\u2014()]{1,40})$").find(trimmed)
                        ?: return trimmed.ifBlank { name }
                    val base = match.groupValues[1].trim()
                    val qualifier = trimmed.substring(base.length).lowercase()
                    if (base.isBlank() || conditionQualifiers.any { qualifier.contains(it) }) {
                        return trimmed.ifBlank { name }
                    }
                    return base.ifBlank { name }
                }

                // Prefer the item's own brand over the (possibly just-edited) purchase
                // merchant, same as the receipt-item rename/re-match warranty lookups do.
                val warrantyDeferredByKey = selectedItems
                    .filter { item ->
                        item.category in durableCategories || item.hasWarranty || item.warrantyType != null
                    }
                    .associate { item ->
                        val brandOrMerchant = if (!item.brand.isNullOrBlank()) item.brand else merchantName
                        WarrantyLookupKey(brandOrMerchant, item.category, baseItemName(item.itemName)) to item
                    }
                    .mapValues { (key, _) ->
                        async {
                            receiptParser.findDetailedWarrantyInfo(
                                key.itemName,
                                key.brandOrMerchant,
                                key.category
                            )
                        }
                    }

                // 2. Call Google Search for each item's return policy in parallel ONLY if not already found in initial scan
                val itemsWithSearchPolicies = selectedItems.map { item ->
                    async {
                        // Merge in the manufacturer warranty result, if one was looked up
                        // for this item. A store protection plan (e.g. AppleCare+, set
                        // during the initial scan from data the receipt itself printed --
                        // see ScanReceiptUseCase) always stays the primary displayed
                        // warranty; a manufacturer warranty is added as a secondary
                        // coverage layer in that case rather than overriding it.
                        val brandOrMerchant = if (!item.brand.isNullOrBlank()) item.brand else merchantName
                        val isDurable = item.category in durableCategories || item.hasWarranty || item.warrantyType != null
                        val warranty = if (isDurable) {
                            warrantyDeferredByKey.getValue(
                                WarrantyLookupKey(brandOrMerchant, item.category, baseItemName(item.itemName))
                            ).await()
                        } else null

                        val hasStorePlan = item.warrantyType == "STORE_PLAN" && item.hasWarranty
                        val mfrMonths = warranty?.warranty_months ?: 0
                        val mfrLayer = if (warranty != null && mfrMonths > 0) {
                            val mfrExpiry = purchaseDate.plusMonths(mfrMonths.toLong())
                            com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                                type = com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED,
                                providerName = warranty.provider_name ?: brandOrMerchant,
                                durationMonths = mfrMonths,
                                startDateString = purchaseDate.toString(),
                                expiryDateString = mfrExpiry.toString(),
                                claimPortalUrl = warranty.claim_url,
                                supportPhone = warranty.support_phone,
                                coversAccidental = false,
                                requirements = warranty.requirements,
                                claimSteps = warranty.claim_steps,
                                coveredSummary = warranty.covered_summary,
                                exclusionsSummary = warranty.exclusions_summary
                            )
                        } else null

                        val itemWithWarranty = if (mfrLayer != null && !hasStorePlan) {
                            val mfrExpiry = purchaseDate.plusMonths(mfrMonths.toLong())
                            item.copy(
                                hasWarranty = true,
                                warrantyMonths = mfrMonths,
                                warrantyType = "MANUFACTURER",
                                warrantyProviderName = mfrLayer.providerName,
                                claimPortalUrl = warranty?.claim_url,
                                supportPhone = warranty?.support_phone,
                                requiredForClaim = warranty?.requirements ?: item.requiredForClaim,
                                claimSteps = warranty?.claim_steps ?: item.claimSteps,
                                whatIsCovered = warranty?.covered_summary ?: item.whatIsCovered,
                                whatIsExcluded = warranty?.exclusions_summary ?: item.whatIsExcluded,
                                warrantyExpiryDateString = mfrExpiry.toString(),
                                coverageLayers = item.coverageLayers + mfrLayer,
                                notes = if (warranty?.covered_summary != null) {
                                    if (item.notes.isNullOrBlank()) warranty.covered_summary else "${item.notes}\nWarranty: ${warranty.covered_summary}"
                                } else item.notes
                            )
                        } else if (mfrLayer != null) {
                            item.copy(coverageLayers = item.coverageLayers + mfrLayer)
                        } else {
                            item
                        }

                        val baseItemFavicon = merchantFaviconUrl ?: itemWithWarranty.merchantFaviconUrl
                        // Ensure all items inherit the receipt's global metadata (image, barcode, merchant favicon)
                        val baseItem = itemWithWarranty.copy(
                            merchantName = merchantName,
                            purchaseDateString = purchaseDate.toString(),
                            imageUri = cloudImageUrl,
                            barcodeValue = currentState.receipt.barcodeValue,
                            barcodeFormat = currentState.receipt.barcodeFormat,
                            merchantFaviconUrl = baseItemFavicon
                        )

                        val policyResult = if (!itemWithWarranty.factualReturnDate) {
                            policyDeferredByCategory.getValue(itemWithWarranty.category).await()
                        } else null

                        if (itemWithWarranty.factualReturnDate) {
                            // Return policy was already explicitly printed on the receipt and extracted
                            baseItem.copy(
                                returnPolicySource = "receipt",
                                returnPolicySourceUrl = null,
                                returnDeadlineDateString = itemWithWarranty.returnPolicyDays?.let { purchaseDate.plusDays(it.toLong()).toString() },
                                // Ensure warranty expiry is also relative to purchase date if manually adjusted duration
                                warrantyExpiryDateString = if (baseItem.hasWarranty) purchaseDate.plusMonths(baseItem.warrantyMonths.toLong()).toString() else null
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
                                warrantyExpiryDateString = if (baseItem.hasWarranty) purchaseDate.plusMonths(baseItem.warrantyMonths.toLong()).toString() else null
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

                            // No per-item price check here any more: saving the receipt to
                            // Firestore starts matchReceiptItemsOnScan on the server, which works
                            // out which product each item is at the store, starts tracking the
                            // confident matches (including their first price check), and asks the
                            // user about the rest on the item card.
                        } catch (e: Exception) {
                            android.util.Log.e("ScanViewModel", "Failed to sync to cloud: ${e.message}")
                        }
                    }
                    
                    android.util.Log.d("ScanViewModel", "Successfully saved receipt with ${saved.items.size} items. Transitioning to success.")
                    analyticsManager.logReceiptSaved(itemCount = saved.items.size)
                    _scanState.value = ScanState.ScanSuccess(saved)
                } else {
                    val throwable = result.exceptionOrNull()
                    val userFriendlyError = getUserFriendlyErrorMessage(throwable)
                    android.util.Log.e("ScanViewModel", "Save failed: ${throwable?.message}", throwable)
                    analyticsManager.logReceiptSaveFailed()
                    _scanState.value = ScanState.ScanError(userFriendlyError)
                }
            } catch (e: Exception) {
                val userFriendlyError = getUserFriendlyErrorMessage(e)
                android.util.Log.e("ScanViewModel", "Save exception: ${e.message}", e)
                analyticsManager.logReceiptSaveFailed()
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
        if (_scanState.value is ScanState.SelectItems) {
            analyticsManager.logItemSelectionCanceled()
        }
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

    /** The document scanner or photo picker was opened. [method]: [METHOD_CAMERA] or [METHOD_GALLERY]. */
    fun onScanLaunched(method: String) {
        analyticsManager.logScanStarted(method)
    }

    /** The scanner/picker was closed without capturing or picking anything. */
    fun onScanCanceled(method: String) {
        analyticsManager.logScanCanceled(method)
    }

    /**
     * Mark camera as ready for capture
     */
    fun onCameraReady() {
        if (_scanState.value == ScanState.Idle) {
            _scanState.value = ScanState.CameraReady
        }
    }

    companion object {
        const val METHOD_CAMERA = "camera"
        const val METHOD_GALLERY = "gallery"
    }
}

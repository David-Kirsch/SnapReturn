package com.davidkirsch.snapreturn.domain.usecase

import android.graphics.Bitmap
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.domain.model.CoverageLayer
import com.davidkirsch.snapreturn.domain.model.CoverageType
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.ReceiptItem

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class ScanReceiptUseCase @Inject constructor(
    private val geminiReceiptParser: GeminiReceiptParser
) {
    suspend fun execute(bitmaps: List<Bitmap>): Result<Receipt> = withContext(Dispatchers.IO) {
        try {
            // Call parseReceiptImage directly passing the list of bitmaps
            val parsedReceipt = geminiReceiptParser.parseReceiptImage(bitmaps)
            val cleanItems = filterPurchasedItemsOnly(parsedReceipt.items)

            val receiptMerchantName = parsedReceipt.merchantName ?: "Unknown"
            val purchaseDate = parsedReceipt.purchaseDate

            // Manufacturer warranty lookups (a live Gemini call) used to run here for
            // every parsed item, before the user had even seen the item-selection
            // screen -- wasting a call (and adding latency to the "processing" spinner)
            // for anything they didn't end up keeping. That lookup now happens in
            // ScanViewModel.confirmItemSelection instead, only for selected items,
            // mirroring how the return-policy AI lookup already worked. What's built
            // here is only what costs no extra API call -- a store protection plan and
            // a receipt-printed return window -- both derived entirely from data
            // parseReceiptImage already returned, so the selection screen can still
            // show them immediately.
            val itemsWithLayers = cleanItems.map { item ->
                val existingStoreLayer = item.coverageLayers.find { it.type == CoverageType.STORE_PROTECTION_PLAN }
                val storeLayer = existingStoreLayer ?: if (item.warrantyType == "STORE_PLAN" && item.warrantyMonths > 0) {
                    val storeExpiry = purchaseDate.plusMonths(item.warrantyMonths.toLong())
                    val planName = item.warrantyProviderName.takeIf { !it.isNullOrBlank() }
                        ?: if (receiptMerchantName.contains("Apple", ignoreCase = true)) "AppleCare+" else "$receiptMerchantName Protection Plan"
                    CoverageLayer(
                        type = CoverageType.STORE_PROTECTION_PLAN,
                        providerName = planName,
                        durationMonths = item.warrantyMonths,
                        startDateString = purchaseDate.toString(),
                        expiryDateString = storeExpiry.toString(),
                        claimPortalUrl = null,
                        supportPhone = null,
                        coversAccidental = true,
                        requirements = listOf("Receipt", "Plan Agreement Number or Serial Number"),
                        claimSteps = listOf("Contact provider or visit service desk", "Present receipt and protection plan details")
                    )
                } else null

                val returnLayer = if ((item.returnPolicyDays ?: -1) >= 0 && item.returnDeadlineDate != null) {
                    CoverageLayer(
                        type = CoverageType.RETAILER_RETURN,
                        providerName = receiptMerchantName,
                        durationMonths = 0,
                        startDateString = purchaseDate.toString(),
                        expiryDateString = item.returnDeadlineDate.toString(),
                        claimPortalUrl = null,
                        supportPhone = null,
                        coversAccidental = true,
                        requirements = listOf("Original Receipt", "Original Packaging"),
                        claimSteps = listOf("Bring item and receipt to store", "Request full refund or exchange")
                    )
                } else null

                val allLayers = listOfNotNull(returnLayer, storeLayer)

                if (storeLayer != null) {
                    item.copy(
                        hasWarranty = true,
                        warrantyType = "STORE_PLAN",
                        warrantyProviderName = storeLayer.providerName,
                        warrantyExpiryDateString = storeLayer.expiryDateString,
                        coverageLayers = allLayers
                    )
                } else if (returnLayer != null) {
                    item.copy(coverageLayers = allLayers)
                } else {
                    item
                }
            }

            Result.success(parsedReceipt.copy(items = itemsWithLayers))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun filterPurchasedItemsOnly(items: List<ReceiptItem>): List<ReceiptItem> {
        val ignoredKeywords = listOf(
            "CONTAINER DEPOSIT",
            "CARRY OUT BAG",
            "BAG FEE",
            "TAX",
            "SUBTOTAL",
            "NET SALES",
            "BOTTLE DEPOSIT"
        )

        return items.filter { item ->
            ignoredKeywords.none { keyword ->
                item.itemName.contains(keyword, ignoreCase = true)
            }
        }
    }
}

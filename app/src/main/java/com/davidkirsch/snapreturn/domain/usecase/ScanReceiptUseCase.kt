package com.davidkirsch.snapreturn.domain.usecase

import android.graphics.Bitmap
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.ReceiptItem

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
            
            val durableCategories = listOf("Electronics", "Home", "Jewelry", "Accessories")
            
            val itemsWithWarranty = coroutineScope {
                cleanItems.map { item ->
                    async {
                        if (item.warrantyType == null && item.category in durableCategories) {
                            val warranty = geminiReceiptParser.findDetailedWarrantyInfo(
                                item.itemName, 
                                item.brand ?: parsedReceipt.merchantName ?: "Unknown", 
                                item.category
                            )
                            if (warranty.warranty_months > 0) {
                                val purchaseDate = parsedReceipt.purchaseDate
                                val mfrExpiry = purchaseDate.plusMonths(warranty.warranty_months.toLong())
                                val merchantName = parsedReceipt.merchantName ?: "Unknown"
                                
                                val primaryLayer = com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                                    type = com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED,
                                    providerName = warranty.provider_name ?: merchantName,
                                    durationMonths = warranty.warranty_months,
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

                                val returnLayer = if (item.returnPolicyDays >= 0) {
                                    com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                                        type = com.davidkirsch.snapreturn.domain.model.CoverageType.RETAILER_RETURN,
                                        providerName = merchantName,
                                        durationMonths = 0, // N/A for return window
                                        startDateString = purchaseDate.toString(),
                                        expiryDateString = item.returnDeadlineDate.toString(),
                                        claimPortalUrl = null,
                                        supportPhone = null,
                                        coversAccidental = true, // Returns usually don't care why you return it
                                        requirements = listOf("Original Receipt", "Original Packaging"),
                                        claimSteps = listOf("Bring item and receipt to store", "Request full refund or exchange")
                                    )
                                } else null

                                item.copy(
                                    hasWarranty = true,
                                    warrantyMonths = warranty.warranty_months,
                                    warrantyType = warranty.warranty_type,
                                    warrantyProviderName = warranty.provider_name,
                                    claimPortalUrl = warranty.claim_url,
                                    supportPhone = warranty.support_phone,
                                    requiredForClaim = warranty.requirements,
                                    claimSteps = warranty.claim_steps,
                                    whatIsCovered = warranty.covered_summary,
                                    whatIsExcluded = warranty.exclusions_summary,
                                    warrantyExpiryDateString = mfrExpiry.toString(),
                                    coverageLayers = listOfNotNull(returnLayer, primaryLayer),
                                    notes = if (item.notes.isNullOrBlank()) warranty.covered_summary else "${item.notes}\nWarranty: ${warranty.covered_summary}"
                                )
                            } else {
                                item
                            }
                        } else if (item.warrantyType == "STORE_PLAN") {
                            // Already has a store plan from receipt extraction
                            val purchaseDate = parsedReceipt.purchaseDate
                            val storeExpiry = purchaseDate.plusMonths(item.warrantyMonths.toLong())
                            val merchantName = parsedReceipt.merchantName ?: "Unknown"

                            val storeLayer = com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                                type = com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN,
                                providerName = "${merchantName} Protection Plan",
                                durationMonths = item.warrantyMonths,
                                startDateString = purchaseDate.toString(),
                                expiryDateString = storeExpiry.toString(),
                                claimPortalUrl = null,
                                supportPhone = null,
                                coversAccidental = true,
                                requirements = listOf("Receipt", "Plan Agreement Number"),
                                claimSteps = listOf("Visit store service desk", "Present receipt and protection plan details")
                            )

                            val returnLayer = if (item.returnPolicyDays >= 0) {
                                com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                                    type = com.davidkirsch.snapreturn.domain.model.CoverageType.RETAILER_RETURN,
                                    providerName = merchantName,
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

                            item.copy(
                                hasWarranty = true,
                                warrantyExpiryDateString = storeExpiry.toString(),
                                coverageLayers = listOfNotNull(returnLayer, storeLayer)
                            )
                        } else {
                            item
                        }
                    }
                }.awaitAll()
            }

            Result.success(parsedReceipt.copy(items = itemsWithWarranty))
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
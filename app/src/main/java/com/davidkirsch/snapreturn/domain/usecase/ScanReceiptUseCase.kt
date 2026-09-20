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

            // Warranty lookups are cached server-side per (brand, category, item
            // name). When a receipt has multiple items that reduce to the same
            // brand/category/item-name combination (e.g. two color variants whose
            // printed names both came through identically), firing one
            // independent live call per item wastes API calls, and two
            // near-simultaneous calls for the identical question aren't perfectly
            // deterministic -- they can come back with different answers. Share
            // one in-flight lookup per distinct combination instead of firing one
            // per item.
            data class WarrantyLookupKey(
                val brandOrMerchant: String,
                val category: String,
                val itemName: String
            )

            // A manufacturer's warranty essentially never varies by color or
            // size, so two variants of the same product (e.g. "Breliio Storm
            // (Steel Gray)" and "Breliio Storm (Eclipse Black)") should share
            // one lookup rather than each firing (and paying for) its own
            // live call and risking two differently-worded answers for what
            // is really the same policy. Strip a trailing "(...)" qualifier
            // before grouping/keying so those variants collapse together.
            fun baseItemName(name: String) = name.replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim().ifBlank { name }

            val receiptMerchantName = parsedReceipt.merchantName ?: "Unknown"
            val itemsWithLookupInfo = cleanItems.map { item ->
                val brandOrMerchant = if (!item.brand.isNullOrBlank()) item.brand else receiptMerchantName
                val isDurable = item.category in durableCategories || item.hasWarranty || item.warrantyType != null
                Triple(item, brandOrMerchant, isDurable)
            }

            val itemsWithWarranty = coroutineScope {
                val warrantyDeferredByKey = itemsWithLookupInfo
                    .filter { (_, _, isDurable) -> isDurable }
                    .associate { (item, brandOrMerchant, _) ->
                        WarrantyLookupKey(brandOrMerchant, item.category, baseItemName(item.itemName)) to item
                    }
                    .mapValues { (key, item) ->
                        async {
                            geminiReceiptParser.findDetailedWarrantyInfo(
                                key.itemName,
                                key.brandOrMerchant,
                                key.category
                            )
                        }
                    }

                itemsWithLookupInfo.map { (item, brandOrMerchant, isDurable) ->
                    async {
                        val purchaseDate = parsedReceipt.purchaseDate
                        val merchantName = receiptMerchantName

                        // Always query Gemini for manufacturer warranty details based on item name and brand
                        val warranty = if (isDurable) {
                            warrantyDeferredByKey.getValue(
                                WarrantyLookupKey(brandOrMerchant, item.category, baseItemName(item.itemName))
                            ).await()
                        } else null

                        val mfrMonths = warranty?.warranty_months ?: 0
                        // 1. Manufacturer Warranty Layer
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

                        // 2. Store Protection Plan Layer (if seen on receipt, e.g. AppleCare+)
                        val existingStoreLayer = item.coverageLayers.find { it.type == com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN }
                        val storeLayer = existingStoreLayer ?: if (item.warrantyType == "STORE_PLAN" && item.warrantyMonths > 0) {
                            val storeExpiry = purchaseDate.plusMonths(item.warrantyMonths.toLong())
                            val planName = item.warrantyProviderName.takeIf { !it.isNullOrBlank() }
                                ?: if (merchantName.contains("Apple", ignoreCase = true)) "AppleCare+" else "${merchantName} Protection Plan"
                            com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                                type = com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN,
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

                        // 3. Retailer Return Window Layer
                        val returnLayer = if ((item.returnPolicyDays ?: -1) >= 0 && item.returnDeadlineDate != null) {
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

                        val allLayers = listOfNotNull(returnLayer, storeLayer, mfrLayer)

                        if (mfrLayer != null || storeLayer != null) {
                            val primaryWarrantyMonths = storeLayer?.durationMonths ?: mfrLayer?.durationMonths ?: 0
                            val primaryWarrantyType = if (storeLayer != null) "STORE_PLAN" else "MANUFACTURER"
                            val primaryExpiry = purchaseDate.plusMonths(primaryWarrantyMonths.toLong())

                            item.copy(
                                hasWarranty = true,
                                warrantyMonths = primaryWarrantyMonths,
                                warrantyType = primaryWarrantyType,
                                warrantyProviderName = storeLayer?.providerName ?: mfrLayer?.providerName ?: brandOrMerchant,
                                claimPortalUrl = warranty?.claim_url ?: item.claimPortalUrl,
                                supportPhone = warranty?.support_phone ?: item.supportPhone,
                                requiredForClaim = warranty?.requirements ?: item.requiredForClaim,
                                claimSteps = warranty?.claim_steps ?: item.claimSteps,
                                whatIsCovered = warranty?.covered_summary ?: item.whatIsCovered,
                                whatIsExcluded = warranty?.exclusions_summary ?: item.whatIsExcluded,
                                warrantyExpiryDateString = primaryExpiry.toString(),
                                coverageLayers = allLayers,
                                notes = if (warranty?.covered_summary != null) {
                                    if (item.notes.isNullOrBlank()) warranty.covered_summary else "${item.notes}\nWarranty: ${warranty.covered_summary}"
                                } else item.notes
                            )
                        } else if (returnLayer != null) {
                            item.copy(coverageLayers = listOf(returnLayer))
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
package com.snapreturn.app.domain.usecase

import android.graphics.Bitmap
import com.snapreturn.app.data.local.dao.GeminiReceiptParser
import com.snapreturn.app.domain.model.Receipt
import com.snapreturn.app.domain.model.ReceiptItem

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import javax.inject.Inject

class ScanReceiptUseCase @Inject constructor(
    private val geminiReceiptParser: GeminiReceiptParser
) {
    suspend fun execute(bitmap: Bitmap): Result<Receipt> = withContext(Dispatchers.IO) {
        try {
            // Call parseReceiptImage directly passing the image Bitmap
            val parsedReceipt = geminiReceiptParser.parseReceiptImage(bitmap)
            val cleanItems = filterPurchasedItemsOnly(parsedReceipt.items)
            
            val durableCategories = listOf("Electronics", "Home", "Jewelry", "Accessories")
            
            val itemsWithWarranty = coroutineScope {
                cleanItems.map { item ->
                    async {
                        if (item.warrantyType == null && item.category in durableCategories) {
                            val warranty = geminiReceiptParser.findDetailedWarrantyInfo(
                                item.itemName, 
                                parsedReceipt.merchantName ?: "Unknown", 
                                item.category
                            )
                            if (warranty.warranty_months > 0) {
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
                                    warrantyExpiryDate = parsedReceipt.purchaseDate.plusMonths(warranty.warranty_months.toLong()),
                                    notes = if (item.notes.isNullOrBlank()) warranty.covered_summary else "${item.notes}\nWarranty: ${warranty.covered_summary}"
                                )
                            } else {
                                item
                            }
                        } else if (item.warrantyType == "STORE_PLAN") {
                            // Already has a store plan from receipt extraction
                            item.copy(
                                hasWarranty = true,
                                warrantyExpiryDate = parsedReceipt.purchaseDate.plusMonths(item.warrantyMonths.toLong())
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
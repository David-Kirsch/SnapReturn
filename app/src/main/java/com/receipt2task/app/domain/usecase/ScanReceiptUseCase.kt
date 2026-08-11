package com.receipt2task.app.domain.usecase

import android.graphics.Bitmap
import com.receipt2task.app.data.local.dao.GeminiReceiptParser
import com.receipt2task.app.domain.model.Receipt
import com.receipt2task.app.domain.model.ReceiptItem

import javax.inject.Inject

class ScanReceiptUseCase @Inject constructor(
    private val geminiReceiptParser: GeminiReceiptParser
) {
    suspend fun execute(bitmap: Bitmap): Result<Receipt> {
        return try {
            // Call parseReceiptImage directly passing the image Bitmap
            val parsedReceipt = geminiReceiptParser.parseReceiptImage(bitmap)
            val cleanItems = filterPurchasedItemsOnly(parsedReceipt.items)

            Result.success(parsedReceipt.copy(items = cleanItems))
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
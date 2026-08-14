package com.snapreturn.app.data.local.dao

import android.graphics.Bitmap
import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.snapreturn.app.domain.model.Receipt
import com.snapreturn.app.domain.model.ReceiptItem
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.snapreturn.app.di.ParsingModel
import com.snapreturn.app.di.SearchModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class GeminiReceiptParser @Inject constructor(
    @ParsingModel private val generativeModel: GenerativeModel,
    @SearchModel private val searchModel: GenerativeModel
) {
    private val moshi = Moshi.Builder().build()

    @JsonClass(generateAdapter = true)
    data class ParsedReceipt(
        val merchant: String? = null,
        val purchase_date: String? = null,
        val total_amount: Double? = null,
        val return_policy_days: Int? = null,
        val barcode_value: String? = null,
        val barcode_format: String? = null,
        val items: List<ParsedItem> = emptyList()
    )

    @JsonClass(generateAdapter = true)
    data class ParsedItem(
        val name: String,
        val price: Double = 0.0,
        val return_days: Int? = null,
        val category: String = "Other"
    )

    data class PolicyResult(
        val returnDays: Int,
        val notes: String?,
        val confidence: String?
    )

    /**
     * Parse receipt directly from Image Bitmap using Gemini Vision
     */
    suspend fun parseReceiptImage(bitmap: Bitmap): Receipt {
        return try {
            val promptText = """
                Extract purchasable items from this receipt image into strict JSON format.
                
               RETURN POLICY EXTRACTION RULES:
    1. PRINTED RECEIPT ONLY: Extract the "return_days" or "return_policy_days" ONLY if a specific return window or "Return by" date is explicitly printed on the receipt (either for the whole receipt or for individual items).
    2. NO GUESSING: If there is no return policy or return window printed on the receipt, set "return_days" and "return_policy_days" to null. DO NOT assume or guess based on the merchant name.
    3. BARCODE EXTRACTION: Look for any barcodes on the receipt. If a barcode string is printed beneath or above the barcode lines, extract it into "barcode_value". Identify its type (e.g., CODE_128, UPC_A, QR_CODE) and set "barcode_format".

                CATEGORY INSTRUCTIONS:
                Assign each item to one of these specific categories based on its type:
                - "Clothing" (Apparel, shoes, etc.)
                - "Electronics" (Computers, TVs, phones, gadgets)
                - "Jewelry" (Watches, rings, necklaces)
                - "Accessories" (Bags, hats, belts, sunglasses)
                - "Home" (Furniture, decor, kitchenware)
                - "Groceries" (Food, drinks)
                - "Other" (Anything else)

                CRITICAL SPATIAL RULES:
                1. Read line-by-line horizontally. Match each item description directly to the price printed on its exact right-hand side.
                2. If an item name wraps across two text lines before a price, combine them into one item name.
                3. Ignore printed discount lines like "Reg $5.99" or "Savings with Prime ($1.00)". Use ONLY the final line charge ($4.99).
                4. Exclude non-returnable fees: "CONTAINER DEPOSIT", "CARRY OUT BAG CHARGE", "TAX", "SUBTOTAL", and "NET SALES".

                JSON OUTPUT FORMAT:
                {
                  "merchant": "Whole Foods Market",
                  "purchase_date": "YYYY-MM-DD",
                  "total_amount": 13.16,
                  "return_policy_days": 30,
                  "barcode_value": "092049182390",
                  "barcode_format": "CODE_128",
                  "items": [
                    {
                      "name": "SUNST FLV BMB CHERRY TOM",
                      "price": 4.99,
                      "return_days": 30,
                      "category": "Groceries"
                    }
                  ]
                }

                Respond ONLY with valid JSON.
            """.trimIndent()

            // Pass both prompt text and bitmap directly to Gemini
            val inputContent = content {
                image(bitmap)
                text(promptText)
            }

            val response = generativeModel.generateContent(inputContent)
            val responseText = response.text ?: throw Exception("Empty response from Gemini Vision")

            val jsonAdapter = moshi.adapter(ParsedReceipt::class.java)
            val parsedData = jsonAdapter.fromJson(extractJsonFromResponse(responseText))
                ?: throw Exception("Failed to parse Gemini JSON response")

            parsedData.toDomainModel()
        } catch (e: Exception) {
            Log.e("GeminiReceiptParser", "Failed to parse receipt image", e)
            throw Exception("Receipt parsing failed: ${e.message}", e)
        }
    }

    /**
     * Identify the standard US return policy length for an item from a specific merchant using Google Search.
     */
    suspend fun findReturnPolicy(itemName: String, merchantName: String): PolicyResult {
        return try {
            val promptText = """
                Identify the standard US return policy length for $itemName purchased from $merchantName.
                Search for the most current information available online.

                Return ONLY valid JSON matching this schema:
                {
                  "return_days": Int, // Integer number of days (e.g., 30, 90, 14). Default to 30 if unknown.
                  "confidence": "high" | "low",
                  "notes": "Short string explaining any special condition, e.g., '14 days for electronics'"
                }
            """.trimIndent()

            val response = searchModel.generateContent(promptText)
            val responseText = response.text ?: throw Exception("Empty response from Search Gemini")
            
            val jsonString = extractJsonFromResponse(responseText)
            val adapter = moshi.adapter(Map::class.java)
            val result = adapter.fromJson(jsonString) as? Map<*, *>
            
            // Handle different number types from Moshi
            val daysValue = result?.get("return_days")
            val days = when (daysValue) {
                is Double -> daysValue.toInt()
                is Int -> daysValue
                is Long -> daysValue.toInt()
                is String -> daysValue.toIntOrNull() ?: 30
                else -> 30
            }
            
            val notes = result?.get("notes") as? String
            val confidence = result?.get("confidence") as? String
            
            Log.d("GeminiReceiptParser", "Policy search for $itemName at $merchantName: $days days, notes: $notes, confidence: $confidence")
            PolicyResult(days, notes, confidence)
        } catch (e: Exception) {
            Log.w("GeminiReceiptParser", "Failed to fetch return policy for $itemName, defaulting to 30", e)
            PolicyResult(30, null, "low")
        }
    }

    private fun extractJsonFromResponse(response: String): String {
        val jsonStart = response.indexOf("{")
        val jsonEnd = response.lastIndexOf("}") + 1
        return if (jsonStart >= 0 && jsonEnd > jsonStart) {
            response.substring(jsonStart, jsonEnd)
        } else {
            response
        }
    }

    fun parsePurchaseDateOrDefault(rawDateString: String?): LocalDate {
        if (rawDateString.isNullOrBlank()) return LocalDate.now()
        return try {
            LocalDate.parse(rawDateString.trim(), DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (e: Exception) {
            LocalDate.now()
        }
    }

    private fun ParsedReceipt.toDomainModel(): Receipt {
        val purchaseDate = parsePurchaseDateOrDefault(purchase_date)
        val merchantNameValue = merchant.takeUnless { it.isNullOrBlank() } ?: "Whole Foods Market"

        val domainItems = items.filter { it.price > 0.0 }.map { item ->
            // Use -1 as sentinel for "unknown policy" to skip follow-up call if known (>= 0)
            val itemReturnDays = item.return_days ?: -1
            
            ReceiptItem(
                id = "${System.nanoTime()}",
                receiptId = "${System.currentTimeMillis()}",
                itemName = item.name.trim(),
                description = null,
                quantity = 1,
                unitPrice = item.price,
                totalPrice = item.price,
                // If unknown, use a dummy date (yesterday) which won't be seen by user if we handle UI
                returnDeadlineDate = if (itemReturnDays >= 0) purchaseDate.plusDays(itemReturnDays.toLong()) else purchaseDate.minusDays(1),
                returnPolicyDays = itemReturnDays,
                category = item.category,
                notes = null,
                merchantName = merchantNameValue,
                createdAt = System.currentTimeMillis()
            )
        }

        val calculatedTotal = total_amount ?: domainItems.sumOf { it.totalPrice }
        val finalReturnPolicy = if (return_policy_days != null) "Return within $return_policy_days days" else "Unknown policy"

        return Receipt(
            id = "${System.currentTimeMillis()}",
            merchantName = merchantNameValue,
            merchantAddress = null,
            purchaseDate = purchaseDate,
            totalAmount = calculatedTotal,
            items = domainItems,
            imageUri = null,
            barcodeValue = barcode_value,
            barcodeFormat = barcode_format,
            rawOcrText = "",
            returnPolicy = finalReturnPolicy,
            createdAt = System.currentTimeMillis()
        )
    }
}

package com.receipt2task.app.data.local.dao

import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.receipt2task.app.domain.model.Receipt
import com.receipt2task.app.domain.model.ReceiptItem
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * GeminiReceiptParser - Uses Google Gemini AI to parse OCR text from receipts
 * Extracts merchant name, purchase date, return policy, and line items with return deadlines
 */
class GeminiReceiptParser(
    private val generativeModel: GenerativeModel
) {
    private val moshi = Moshi.Builder().build()

    @JsonClass(generateAdapter = true)
    data class ParsedReceipt(
        val merchant: String,
        val purchase_date: String,
        val total_amount: Double = 0.0,
        val return_policy_days: Int = 30,
        val items: List<ParsedItem> = emptyList()
    )

    @JsonClass(generateAdapter = true)
    data class ParsedItem(
        val name: String,
        val quantity: Double,
        val price: Double,
        val return_days: Int = 30
    )

    /**
     * Parse OCR text and extract structured receipt data using Gemini
     * @param ocrText Raw text extracted from receipt image via ML Kit OCR
     * @return Receipt domain model with parsed merchant, items, and return deadlines
     */
    suspend fun parseReceiptText(ocrText: String): Receipt {
        return try {
            // Create structured Gemini prompt for JSON output
            val prompt = buildGeminiPrompt(ocrText)
            
            // Call Gemini API
            val response = generativeModel.generateContent(prompt)
            val responseText = response.text ?: throw Exception("Empty response from Gemini")

            // Parse JSON response
            val jsonAdapter = moshi.adapter(ParsedReceipt::class.java)
            val parsedData = jsonAdapter.fromJson(extractJsonFromResponse(responseText))
                ?: throw Exception("Failed to parse Gemini response")

            // Transform to domain model
            parsedData.toDomainModel(ocrText)

        } catch (e: Exception) {
            Log.e("GeminiReceiptParser", "Failed to parse receipt", e)
            throw Exception("Receipt parsing failed: ${e.message}", e)
        }
    }

    /**
     * Build structured prompt for Gemini to extract receipt data in JSON format
     */
    private fun buildGeminiPrompt(ocrText: String): String {
        return """
            Parse this receipt text and extract the following information in JSON format.
            
            Receipt Text:
            $ocrText
            
            Please respond ONLY with valid JSON in this exact format:
            {
              "merchant": "store name",
              "purchase_date": "YYYY-MM-DD",
              "total_amount": 99.99,
              "return_policy_days": 30,
              "items": [
                {
                  "name": "item name",
                  "quantity": 1,
                  "price": 9.99,
                  "return_days": 30
                }
              ]
            }
            
            Instructions:
            1. Extract merchant/store name
            2. Extract purchase date (format as YYYY-MM-DD)
            3. Extract total amount if available
            4. Extract general return policy in days (if not found, default to 30)
            5. Extract each line item with name, quantity, and price
            6. Extract return deadline in days (use general policy if not item-specific)
            7. Respond ONLY with valid JSON, no additional text
        """.trimIndent()
    }

    /**
     * Extract JSON object from Gemini response (may contain extra text)
     */
    private fun extractJsonFromResponse(response: String): String {
        val jsonStart = response.indexOf("{")
        val jsonEnd = response.lastIndexOf("}") + 1
        
        return if (jsonStart >= 0 && jsonEnd > jsonStart) {
            response.substring(jsonStart, jsonEnd)
        } else {
            response
        }
    }

    /**
     * Transform parsed receipt data to domain model
     */
    private fun ParsedReceipt.toDomainModel(ocrText: String): Receipt {
        val purchaseDate = LocalDate.parse(purchase_date, DateTimeFormatter.ISO_DATE)
        
        val domainItems = items.map { item ->
            ReceiptItem(
                id = "${System.nanoTime()}",
                receiptId = "${System.currentTimeMillis()}",
                itemName = item.name,
                description = null,
                quantity = item.quantity.toInt(),
                unitPrice = item.price,
                totalPrice = item.price * item.quantity,
                returnDeadlineDate = purchaseDate.plusDays(item.return_days.toLong()),
                returnPolicyDays = item.return_days,
                notes = null,
                createdAt = System.currentTimeMillis()
            )
        }
        
        return Receipt(
            id = "${System.currentTimeMillis()}",
            merchantName = merchant,
            merchantAddress = null,
            purchaseDate = purchaseDate,
            totalAmount = total_amount,
            items = domainItems,
            imageUri = null,
            rawOcrText = ocrText,
            returnPolicy = "Return within $return_policy_days days",
            createdAt = System.currentTimeMillis()
        )
    }
}


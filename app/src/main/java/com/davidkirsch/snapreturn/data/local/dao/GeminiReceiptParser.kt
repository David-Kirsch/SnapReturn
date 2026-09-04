package com.davidkirsch.snapreturn.data.local.dao

import android.graphics.Bitmap
import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.davidkirsch.snapreturn.di.ParsingModel
import com.davidkirsch.snapreturn.di.SearchModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class GeminiReceiptParser @Inject constructor(
    @ParsingModel private val generativeModel: GenerativeModel,
    @SearchModel private val searchModel: GenerativeModel
) {
    private val moshi = Moshi.Builder()
        .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
        .build()

    @JsonClass(generateAdapter = true)
    data class ParsedReceipt(
        val merchant: String? = null,
        val purchase_date: String? = null,
        val total_amount: Double? = null,
        val return_policy_days: Int? = null,
        val barcode_value: String? = null,
        val barcode_format: String? = null,
        val payment_method: String? = null, // e.g., "VISA", "MASTERCARD", "CASH", "GIFT_CARD"
        val items: List<ParsedItem> = emptyList()
    )

    @JsonClass(generateAdapter = true)
    data class ParsedItem(
        val name: String,
        val price: Double = 0.0,
        val return_days: Int? = null,
        val category: String = "Other",
        val brand: String? = null, // e.g., "Sony", "Apple", "Nike"
        // --- Warranty Additions ---
        val is_protection_plan: Boolean = false, // true if this line is AppleCare, GeekSquad, etc.
        val plan_covers_item_name: String? = null, // item name this plan attaches to (if identifiable)
        val warranty_months: Int? = null, // explicitly stated duration (e.g., 24 for 2-year plan)
        val warranty_type: String? = null // "STORE_PLAN", "MANUFACTURER", or null
    )

    data class PolicyResult(
        val returnDays: Int,
        val notes: String?,
        val confidence: String?,
        val domain: String? = null
    )

    @JsonClass(generateAdapter = true)
    data class DetailedWarrantyResult(
        val warranty_months: Int,
        val warranty_type: String, // "MANUFACTURER" | "STORE_PLAN" | "LIFETIME" | "NONE"
        val provider_name: String?, // e.g. "Sony Electronics"
        val claim_url: String?, // e.g. "https://us.esupport.sony.com"
        val support_phone: String?, // e.g. "1-800-222-7669"
        val requirements: List<String>, // ["Serial Number (on ear cup)", "Original Receipt / Invoice"]
        val claim_steps: List<String>, // ["Locate serial number on headband", "Submit proof of purchase online", "Ship with prepaid label"]
        val covered_summary: String?, // "Internal hardware failure, speaker driver defect, charging failure"
        val exclusions_summary: String?, // "Cracked headband from drops, liquid immersion, ear pad foam wear"
        val confidence: String,
        val additional_layers: List<CoverageLayerResult> = emptyList()
    )

    @JsonClass(generateAdapter = true)
    data class CoverageLayerResult(
        val type: String, // "STORE_PROTECTION_PLAN", "MANUFACTURER_LIMITED", "CREDIT_CARD_EXTENDED", "CREDIT_CARD_PURCHASE_PROTECTION", "PURCHASE_PROTECTION"
        val provider_name: String,
        val duration_months: Int,
        val claim_url: String?,
        val support_phone: String?,
        val covers_accidental: Boolean,
        val requirements: List<String>,
        val claim_steps: List<String>,
        val covered_summary: String?,
        val exclusions_summary: String?
    )

    /**
     * Parse receipt directly from Image Bitmaps using Gemini Vision.
     * Supports multiple images for long receipts.
     */
    suspend fun parseReceiptImage(bitmaps: List<Bitmap>): Receipt {
        return try {
            val promptText = """
                Extract purchasable items from these receipt images into strict JSON format.
                I have provided ${bitmaps.size} images of the same receipt, possibly capturing different sections. 
                Combine the information from all images, ensuring no duplicate items are added if they appear in multiple overlaps.
                
               RETURN POLICY EXTRACTION RULES:
    1. PRINTED RECEIPT ONLY: Extract the "return_days" or "return_policy_days" ONLY if a specific return window or "Return by" date is explicitly printed on the receipt (either for the whole receipt or for individual items).
    2. NO GUESSING: If there is no return policy or return window printed on the receipt, set "return_days" and "return_policy_days" to null. DO NOT assume or guess based on the merchant name.
    3. BARCODE EXTRACTION: Look for any barcodes on the receipt. If a barcode string is printed beneath or above the barcode lines, extract it into "barcode_value". Identify its type (e.g., CODE_128, UPC_A, QR_CODE) and set "barcode_format".
    
                WARRANTY & PROTECTION PLAN RULES:
                1. EXPLICIT PLANS ONLY: Look for standalone purchased protection plans, care packs, or warranty line items (e.g., "AppleCare+", "Geek Squad Protection", "2-Yr Protection Plan", "Allstate Extended Warranty", "Asurion").
                2. If a line item is a protection plan:
                - Set "is_protection_plan": true
                - Extract duration in months into "warranty_months" (e.g., "2-Yr" -> 24, "1 Year" -> 12). If unspecified, set to null.
                - Set "warranty_type": "STORE_PLAN"
                - If it clearly associates with an adjacent item on the receipt, set "plan_covers_item_name" to that item's exact name.
                3. For standard retail items without an extra purchased plan, set "is_protection_plan": false, "warranty_months": null, and "warranty_type": null. DO NOT guess manufacturer warranties from the image.

                CATEGORY & BRAND INSTRUCTIONS:
                1. BRAND EXTRACTION: For each item, try to identify the manufacturer or brand name from the description (e.g., if description is "Whoop 4.0 Onyx", brand is "Whoop"). If unknown, set to null.
                2. CATEGORIES: Assign each item to one of these:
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
                  "payment_method": "VISA" | "MASTERCARD" | "AMEX" | "DISCOVER" | "CASH" | "GIFT_CARD" | "OTHER",
                  "items": [
                    {
                        "name": "Sony WH-1000XM5 Headphones",
                        "price": 299.99,
                        "return_days": 14,
                        "category": "Electronics",
                        "brand": "Sony",
                        "is_protection_plan": false,
                        "plan_covers_item_name": null,
                        "warranty_months": null,
                        "warranty_type": null
                      },
                      {
                        "name": "2-Yr Geek Squad Accidental Protection",
                        "price": 49.99,
                        "return_days": 14,
                        "category": "Other",
                        "is_protection_plan": true,
                        "plan_covers_item_name": "Sony WH-1000XM5 Headphones",
                        "warranty_months": 24,
                        "warranty_type": "STORE_PLAN"
                       }
                  ]
                }

                Respond ONLY with valid JSON.
            """.trimIndent()

            // Pass all bitmaps directly to Gemini
            val inputContent = content {
                bitmaps.forEach { image(it) }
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
     * Identify the official website domain for a given merchant (store/retailer).
     */
    suspend fun findMerchantDomain(merchantName: String): String? {
        val localDomain = com.davidkirsch.snapreturn.presentation.ui.utils.MerchantUtils.getMerchantDomain(merchantName)
        if (localDomain != null) return localDomain

        return try {
            val promptText = """
                Identify the official website domain for the store, retailer, or merchant "$merchantName".
                Search for the most current official website domain available online.
            
                Return ONLY valid JSON matching this schema:
                {
                  "domain": "String (Mandatory. The clean root domain of the merchant store, e.g., 'target.com', 'nordstrom.com', 'traderjoes.com'. Return clean root domain or null if unknown.)"
                }
            """.trimIndent()

            val response = searchModel.generateContent(promptText)
            val responseText = response.text ?: return null
            val jsonString = extractJsonFromResponse(responseText)
            val adapter = moshi.adapter(Map::class.java)
            val result = adapter.fromJson(jsonString) as? Map<*, *>
            (result?.get("domain") as? String)?.trim()?.lowercase()
                ?.removePrefix("http://")?.removePrefix("https://")?.removePrefix("www.")?.removeSuffix("/")
                ?.takeIf { it.isNotBlank() && it.contains(".") && !it.contains(" ") }
        } catch (e: Exception) {
            Log.w("GeminiReceiptParser", "Failed to fetch domain for merchant $merchantName", e)
            null
        }
    }

    /**
     * Identify the standard US return policy length for an item from a specific merchant using Google Search.
     */
    suspend fun findReturnPolicy(itemName: String, merchantName: String): PolicyResult {
        return try {
            val promptText = """
                Identify the standard US return policy length and official website domain for $itemName purchased from $merchantName.
                Search for the most current information available online.
            
                Return ONLY valid JSON matching this schema:
                {
                  "return_days": Int, // Integer number of days (e.g., 30, 90, 14). Default to 30 if unknown.
                  "confidence": "high" | "low",
                  "notes": "Short string explaining any special condition, e.g., '14 days for electronics'",
                  "domain": "String (The clean root domain of the merchant store '$merchantName', e.g., 'target.com', 'nordstrom.com'. DO NOT return the brand/manufacturer domain of '$itemName' unless the merchant store itself is that brand.)"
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
            val domain = (result?.get("domain") as? String)?.trim()?.lowercase()?.removePrefix("http://")?.removePrefix("https://")?.removePrefix("www.")?.removeSuffix("/")
            val notes = result?.get("notes") as? String
            val confidence = result?.get("confidence") as? String
            
            Log.d("GeminiReceiptParser", "Policy search for $itemName at $merchantName: $days days, notes: $notes, confidence: $confidence, domain: $domain")
            PolicyResult(days, notes, confidence, domain)
        } catch (e: Exception) {
            Log.w("GeminiReceiptParser", "Failed to fetch return policy for $itemName, defaulting to 30", e)
            PolicyResult(30, null, "low", null)
        }
    }

    /**
     * Identify the official US manufacturer warranty and claim filing process for an item using Google Search grounding.
     */
    suspend fun findDetailedWarrantyInfo(
        itemName: String,
        brandOrMerchant: String,
        category: String
    ): DetailedWarrantyResult {
        val nonDurable = listOf("Groceries", "Clothing", "Accessories")
        if (category in nonDurable) {
            return DetailedWarrantyResult(
                warranty_months = 0,
                warranty_type = "NONE",
                provider_name = null,
                claim_url = null,
                support_phone = null,
                requirements = emptyList(),
                claim_steps = emptyList(),
                covered_summary = null,
                exclusions_summary = null,
                confidence = "high"
            )
        }

        return try {
            val promptText = """
            Search for the official US standard manufacturer warranty and claim filing process for:
            Item: "$itemName"
            Brand/Merchant: "$brandOrMerchant"
            Category: "$category"

            Extract accurate and specific claim details from official manufacturer support documentation.
            Also identify if there are common secondary coverage layers like CREDIT_CARD_EXTENDED (typically +1 yr) or PURCHASE_PROTECTION (90-120 days).

            Schema required (respond ONLY with valid JSON):
            {
              "warranty_months": Int, // standard duration (e.g. 12, 24). Default to 12 for electronics if ambiguous.
              "warranty_type": "MANUFACTURER" | "STORE_PLAN" | "LIFETIME" | "NONE",
              "provider_name": "Official manufacturer name or brand",
              "claim_url": "Direct official support URL to register/file a claim or check coverage",
              "support_phone": "Official US customer support phone number if readily available, else null",
              "requirements": [
                "Item 1 needed (e.g. Serial Number on bottom of device)",
                "Item 2 needed (e.g. Itemized Store Receipt / Invoice)"
              ],
              "claim_steps": [
                "Step 1: Locate the serial number on the unit or packaging",
                "Step 2: Visit the support portal or call the helpline",
                "Step 3: Upload your exported proof of purchase receipt"
              ],
              "covered_summary": "Specific components and failures covered under standard warranty",
              "exclusions_summary": "Specific exclusions (e.g., accidental drop, liquid damage, cosmetic wear)",
              "confidence": "high" | "low",
              "additional_layers": [
                {
                   "type": "CREDIT_CARD_EXTENDED" | "PURCHASE_PROTECTION",
                   "provider_name": "Major US Credit Cards (Amex/Chase/Citi)",
                   "duration_months": 12,
                   "claim_url": null,
                   "support_phone": null,
                   "covers_accidental": false,
                   "requirements": ["Original Receipt", "Manufacturer Warranty Statement", "Card Statement showing purchase"],
                   "claim_steps": ["Wait for manufacturer warranty to expire", "File claim via your card's benefits portal"],
                   "covered_summary": "Extends manufacturer defect coverage",
                   "exclusions_summary": "Same as manufacturer exclusions"
                }
              ]
            }
        """.trimIndent()

            val response = searchModel.generateContent(promptText)
            val responseText = response.text ?: throw Exception("Empty search response")
            val jsonString = extractJsonFromResponse(responseText)

            val adapter = moshi.adapter(DetailedWarrantyResult::class.java)
            adapter.fromJson(jsonString) ?: throw Exception("Failed to deserialize warranty data")
        } catch (e: Exception) {
            Log.e("GeminiReceiptParser", "Error fetching detailed warranty for $itemName", e)
            DetailedWarrantyResult(
                warranty_months = 12,
                warranty_type = "MANUFACTURER",
                provider_name = brandOrMerchant,
                claim_url = null,
                support_phone = null,
                requirements = listOf("Serial Number", "Proof of Purchase Receipt"),
                claim_steps = listOf(
                    "Locate your item serial number",
                    "Export your proof-of-purchase receipt from SnapReturn",
                    "Contact $brandOrMerchant support to initiate repair/replacement"
                ),
                covered_summary = "Hardware defects, manufacturing flaws, parts & labor.",
                exclusions_summary = "Accidental drops, physical damage, and liquid spills.",
                confidence = "low"
            )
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

    private fun parsePurchaseDateOrDefault(rawDateString: String?): LocalDate {
        if (rawDateString.isNullOrBlank()) return LocalDate.now()
        return try {
            LocalDate.parse(rawDateString.trim(), DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (e: Exception) {
            LocalDate.now()
        }
    }

    private fun ParsedReceipt.toDomainModel(): Receipt {
        val purchaseDate = parsePurchaseDateOrDefault(purchase_date)
        val isDateFound = purchase_date != null
        val merchantNameValue = merchant.takeUnless { it.isNullOrBlank() } ?: "Unknown Merchant"
        val merchantDomain = com.davidkirsch.snapreturn.presentation.ui.utils.MerchantUtils.getMerchantDomain(merchantNameValue)
        val initialFaviconUrl = merchantDomain?.let { "https://www.google.com/s2/favicons?domain=$it&sz=128" }

        // Separate standalone purchased protection plans from actual products
        val protectionPlans = items.filter { it.is_protection_plan }
        val productItems = items.filter { !it.is_protection_plan && it.price > 0.0 }

        val domainItems = productItems.map { item ->
            // Use item-specific return days, fallback to global receipt return days, else -1 sentinel
            val itemReturnDays = item.return_days ?: return_policy_days ?: -1
            
            // Check if an explicit store plan on the receipt belongs to this product
            val matchingPlan = protectionPlans.firstOrNull { plan ->
                plan.plan_covers_item_name?.contains(item.name, ignoreCase = true) == true ||
                item.name.contains(plan.plan_covers_item_name ?: "", ignoreCase = true)
            }

            val finalWarrantyMonths = matchingPlan?.warranty_months ?: item.warranty_months
            val finalWarrantyType = matchingPlan?.warranty_type ?: item.warranty_type

            ReceiptItem(
                id = "${System.nanoTime()}",
                receiptId = "${System.currentTimeMillis()}",
                itemName = item.name.trim(),
                description = null,
                quantity = 1,
                unitPrice = item.price,
                totalPrice = item.price,
                // Default to purchase date if unknown (instead of minus 1 day) to avoid immediate archival
                returnDeadlineDateString = (if (itemReturnDays >= 0) purchaseDate.plusDays(itemReturnDays.toLong()) else purchaseDate).toString(),
                returnPolicyDays = itemReturnDays,
                factualReturnDate = item.return_days != null || return_policy_days != null,
                category = item.category,
                notes = if (matchingPlan != null) "Covered by ${matchingPlan.name}" else null,
                merchantName = merchantNameValue,
                brand = item.brand,
                merchantFaviconUrl = initialFaviconUrl,
                purchaseDateString = purchaseDate.toString(),
                hasWarranty = finalWarrantyMonths != null && finalWarrantyMonths > 0,
                warrantyMonths = finalWarrantyMonths ?: 0,
                warrantyExpiryDateString = if (finalWarrantyMonths != null && finalWarrantyMonths > 0) purchaseDate.plusMonths(finalWarrantyMonths.toLong()).toString() else null,
                warrantyType = finalWarrantyType,
                paymentMethod = payment_method,
                createdAt = System.currentTimeMillis()
            )
        }

        val calculatedTotal = total_amount ?: items.sumOf { it.price }
        val finalReturnPolicy = if (return_policy_days != null) "Return within $return_policy_days days" else "Unknown policy"

        return Receipt(
            id = "${System.currentTimeMillis()}",
            merchantName = merchantNameValue,
            merchantAddress = null,
            purchaseDateString = purchaseDate.toString(),
            totalAmount = calculatedTotal,
            items = domainItems.ifEmpty { 
                // Fallback: if we filtered out everything as protection plans or zero price, 
                // but items isn't empty, map them all as basic items.
                if (items.isNotEmpty()) {
                    items.map { item ->
                        val itemReturnDays = item.return_days ?: return_policy_days ?: -1
                        ReceiptItem(
                            id = "${System.nanoTime()}",
                            receiptId = "${System.currentTimeMillis()}",
                            itemName = item.name.trim(),
                            description = null,
                            quantity = 1,
                            unitPrice = item.price,
                            totalPrice = item.price,
                            returnDeadlineDateString = (if (itemReturnDays >= 0) purchaseDate.plusDays(itemReturnDays.toLong()) else purchaseDate).toString(),
                            returnPolicyDays = itemReturnDays,
                            factualReturnDate = item.return_days != null || return_policy_days != null,
                            category = item.category,
                            notes = null,
                            merchantName = merchantNameValue,
                            brand = item.brand,
                            merchantFaviconUrl = initialFaviconUrl,
                            purchaseDateString = purchaseDate.toString(),
                            hasWarranty = item.warranty_months != null && item.warranty_months > 0,
                            warrantyMonths = item.warranty_months ?: 0,
                            warrantyExpiryDateString = if (item.warranty_months != null && item.warranty_months > 0) purchaseDate.plusMonths(item.warranty_months.toLong()).toString() else null,
                            warrantyType = item.warranty_type,
                            paymentMethod = payment_method,
                            createdAt = System.currentTimeMillis()
                        )
                    }
                } else emptyList()
            },
            imageUri = null,
            barcodeValue = barcode_value,
            barcodeFormat = barcode_format,
            rawOcrText = "",
            isPurchaseDateFound = isDateFound,
            returnPolicy = finalReturnPolicy,
            paymentMethod = payment_method,
            merchantFaviconUrl = initialFaviconUrl,
            createdAt = System.currentTimeMillis()
        )
    }
}

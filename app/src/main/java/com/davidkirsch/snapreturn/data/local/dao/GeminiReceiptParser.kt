package com.davidkirsch.snapreturn.data.local.dao

import android.graphics.Bitmap
import android.util.Log
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.google.firebase.functions.FirebaseFunctions
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeminiReceiptParser @Inject constructor(
    private val preferenceManager: PreferenceManager? = null
) {
    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
    private val functions = FirebaseFunctions.getInstance()
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Retries a suspending network call a couple of times before giving up, so a single
     * transient failure (timeout, flaky connection) doesn't silently leave a receipt item
     * without a return date or warranty info.
     */
    private suspend fun <T> retryIO(times: Int = 2, initialDelayMs: Long = 600, block: suspend () -> T): T {
        var lastError: Exception? = null
        repeat(times) { attempt ->
            try {
                return block()
            } catch (e: Exception) {
                lastError = e
                if (attempt < times - 1) {
                    kotlinx.coroutines.delay(initialDelayMs * (attempt + 1))
                }
            }
        }
        throw lastError ?: IllegalStateException("retryIO failed with no captured error")
    }

    private fun bitmapToBase64(bitmap: Bitmap, maxDimension: Int = 1280): String {
        val width = bitmap.width
        val height = bitmap.height

        val scaledBitmap = if (width > maxDimension || height > maxDimension) {
            val ratio = width.toFloat() / height.toFloat()
            val (targetW, targetH) = if (width > height) {
                maxDimension to (maxDimension / ratio).toInt()
            } else {
                (maxDimension * ratio).toInt() to maxDimension
            }
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }

        val outputStream = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 75, outputStream)
        return Base64.getEncoder().encodeToString(outputStream.toByteArray())
    }

    @JsonClass(generateAdapter = true)
    data class ParsedReceipt(
        val merchant: String? = null,
        // The store's street address as printed (null for online orders); the server
        // geocodes it so price searches look around that store.
        val merchant_address: String? = null,
        val purchase_date: String? = null,
        val total_amount: Double? = null,
        val return_policy_days: Int? = null,
        val barcode_value: String? = null,
        val barcode_format: String? = null,
        val payment_method: String? = null,
        val currency: String? = null,
        val items: List<ParsedItem> = emptyList()
    )

    @JsonClass(generateAdapter = true)
    data class ParsedItem(
        val name: String,
        val price: Double = 0.0,
        val return_days: Int? = null,
        val category: String = "Other",
        val brand: String? = null,
        val is_protection_plan: Boolean = false,
        val plan_covers_item_name: String? = null,
        val warranty_months: Int? = null,
        val warranty_type: String? = null,
        // The line exactly as printed, and the store item number / UPC if the
        // receipt prints one next to it (see parseReceiptWithGemini's prompt).
        val receipt_line: String? = null,
        val item_number: String? = null
    )

    @Serializable
    data class PolicyResult(
        @SerialName("return_days") val returnDays: Int? = null,
        val confidence: String? = null,
        val notes: String? = null,
        val domain: String? = null,
        @SerialName("source_url") val sourceUrl: String? = null,
        @SerialName("statutory_rights_summary") val statutoryRightsSummary: String? = null,
        val verified: Boolean = false,
        @SerialName("policy_source") val policySource: String? = null,
        @SerialName("fetched_at") val fetchedAt: Long? = null,
        @SerialName("from_cache") val fromCache: Boolean = false
    )

    @Serializable
    data class DetailedWarrantyResult(
        @SerialName("warranty_months") val warranty_months: Int? = null,
        @SerialName("warranty_type") val warranty_type: String? = null,
        val brand: String? = null,
        @SerialName("provider_name") val provider_name: String? = null,
        @SerialName("claim_url") val claim_url: String? = null,
        @SerialName("support_phone") val support_phone: String? = null,
        val requirements: List<String> = emptyList(),
        @SerialName("claim_steps") val claim_steps: List<String> = emptyList(),
        @SerialName("covered_summary") val covered_summary: String? = null,
        @SerialName("exclusions_summary") val exclusions_summary: String? = null,
        @SerialName("statutory_rights_summary") val statutory_rights_summary: String? = null,
        val confidence: String? = null,
        val verified: Boolean = false,
        @SerialName("source_url") val source_url: String? = null,
        @SerialName("fetched_at") val fetchedAt: Long? = null,
        @SerialName("from_cache") val fromCache: Boolean = false
    )

    @Serializable
    data class MerchantDomainResult(
        val domain: String? = null,
        @SerialName("source_url") val sourceUrl: String? = null,
        @SerialName("fetched_at") val fetchedAt: Long? = null,
        @SerialName("from_cache") val fromCache: Boolean = false
    )

    @JsonClass(generateAdapter = true)
    data class CoverageLayerResult(
        val type: String,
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

    @JsonClass(generateAdapter = true)
    data class ProductSearchResult(
        val productId: String,
        val title: String,
        val imageUrl: String,
        val price: Double? = null,
        val merchant: String,
        val seller: String,
        val description: String? = null,
        // "google" or "amazon" -- which marketplace this result came from.
        // Used by wishlist item selection to decide whether productId is a
        // Google product_id or an Amazon ASIN (a receipt re-match doesn't
        // need this: the server already restricts results to a single
        // source based on the receipt's merchant, see
        // searchProductsWithDataForSeo). Defaults to "google" so older
        // cached/serialized results without this field still parse.
        val source: String = "google"
    )

    // Search-result titles come straight from the retailer's own listing data
    // (Google Shopping / Amazon, via DataForSEO) and occasionally carry raw
    // spacing artifacts -- most commonly a hyphen that's part of a compound
    // word ("Over-Ear") picking up a stray trailing space ("Over- Ear"),
    // which reads as broken/sloppy rather than a real product name. This
    // only collapses whitespace right after a hyphen that's NOT already
    // preceded by whitespace (i.e. the hyphen is attached to the previous
    // word, so it's a compound-word hyphen) -- a genuine spaced dash used as
    // a clause separator ("iPhone 15 - Unlocked") has whitespace on both
    // sides already and is left untouched. Also collapses any run of
    // repeated whitespace. Applied once here, at the single place every
    // search result (wishlist add-item search AND receipt re-match search)
    // gets parsed, rather than duplicated per screen.
    private fun String.cleanProductTitle(): String =
        this.replace(Regex("""(?<=\S)-\s+"""), "-")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun extractJsonArrayFromResponse(response: String): String {
        val jsonStart = response.indexOf("[")
        val jsonEnd = response.lastIndexOf("]") + 1
        return if (jsonStart >= 0 && jsonEnd > jsonStart) {
            response.substring(jsonStart, jsonEnd)
        } else {
            response
        }
    }

    suspend fun checkSingleProductPrice(receiptId: String, itemId: String): Boolean {
        if (receiptId.isBlank() || itemId.isBlank()) return false
        return try {
            val data = hashMapOf(
                "receiptId" to receiptId,
                "itemId" to itemId,
                "location_code" to (preferenceManager?.userLocationCode ?: 2840),
                "language_code" to (preferenceManager?.userLanguageCode ?: "en")
            )
            // This call is fire-and-forget in the background (no UI spinner
            // waits on it), and the server decides whether this item tracks
            // Amazon or Google Shopping based on the receipt's merchant --
            // so the client can't know in advance which (possibly slower,
            // Amazon Live) path will run. Match the server's 150s
            // timeoutSeconds unconditionally rather than guess; it costs
            // nothing to allow more time on a background call.
            val callable = functions.getHttpsCallable("checkSingleProductPrice")
            callable.setTimeout(150, TimeUnit.SECONDS)
            callable.call(data).await()
            Log.i("GeminiReceiptParser", "checkSingleProductPrice executed for receipt $receiptId item $itemId")
            true
        } catch (e: Exception) {
            Log.e("GeminiReceiptParser", "Failed to check single product price for receipt $receiptId item $itemId", e)
            false
        }
    }

    /** Result of [searchProductsFromLink]. */
    data class LinkSearchResult(
        val products: List<ProductSearchResult> = emptyList(),
        // Store the link is from ("Lowe's"), when recognized -- may differ from the receipt's.
        val linkStore: String? = null,
        // Product name read from the link.
        val productName: String? = null,
        // "no_link", "no_product_name", or "failed"; null on success.
        val error: String? = null
    )

    /**
     * Re-match from a product page link the user pasted or shared to the app: the server
     * reads the product name / model number / Amazon ASIN from the link and searches the
     * receipt's store for it (same search as [searchProducts]).
     */
    suspend fun searchProductsFromLink(link: String, merchant: String, receiptId: String?): LinkSearchResult {
        return try {
            val data = hashMapOf(
                "link" to link,
                "merchant" to merchant,
                "receiptId" to (receiptId ?: ""),
                "location_code" to (preferenceManager?.userLocationCode ?: 2840),
                "language_code" to (preferenceManager?.userLanguageCode ?: "en")
            )
            val callable = functions.getHttpsCallable("searchProductsFromLink")
            callable.setTimeout(240, TimeUnit.SECONDS)
            val result = callable.call(data).await()
            val responseText = (result.data as? Map<*, *>)?.get("text") as? String
                ?: throw Exception("Empty response")
            val obj = org.json.JSONObject(responseText)
            val type = com.squareup.moshi.Types.newParameterizedType(List::class.java, ProductSearchResult::class.java)
            val adapter = moshi.adapter<List<ProductSearchResult>>(type)
            val products = (adapter.fromJson(obj.optJSONArray("products")?.toString() ?: "[]") ?: emptyList())
                .map { it.copy(title = it.title.cleanProductTitle()) }
            fun str(key: String) = obj.optString(key, "").takeIf { it.isNotBlank() && it != "null" }
            LinkSearchResult(products, str("linkStore"), str("productName"), str("error"))
        } catch (e: Exception) {
            Log.e("GeminiReceiptParser", "Failed to search products from link", e)
            LinkSearchResult(error = "failed")
        }
    }

    suspend fun searchProducts(query: String, merchant: String, brand: String?, source: String? = null, receiptId: String? = null): List<ProductSearchResult> {
        return try {
            val data = hashMapOf(
                "query" to query,
                "merchant" to merchant,
                "brand" to (brand ?: ""),
                "source" to (source ?: "google"),
                // A receipt re-match: the server searches around that receipt's store.
                "receiptId" to (receiptId ?: ""),
                "location_code" to (preferenceManager?.userLocationCode ?: 2840),
                "language_code" to (preferenceManager?.userLanguageCode ?: "en")
            )
            // A blank merchant means a wishlist search, restricted server-side
            // to whichever single retailer "source" names ("google" or
            // "amazon" -- the user's choice in the add-item retailer picker);
            // a non-blank merchant means a receipt re-match, which searches
            // Amazon whenever that's the purchase merchant (server-side
            // decision, since we don't want to duplicate its merchant-matching
            // logic here, and "source" is ignored in that case). Either way we
            // can't know client-side whether Amazon's slower Live lookup will
            // run, so always match the Cloud Function's own 150s
            // timeoutSeconds rather than guess -- it costs nothing to allow
            // more time.
            val callable = functions.getHttpsCallable("searchProductsWithDataForSeo")
            callable.setTimeout(240, TimeUnit.SECONDS)
            val result = callable.call(data).await()
            val resultMap = result.data as? Map<*, *>
            val responseText = resultMap?.get("text") as? String ?: throw Exception("Empty response")
            val jsonString = extractJsonArrayFromResponse(responseText)
            val type = com.squareup.moshi.Types.newParameterizedType(List::class.java, ProductSearchResult::class.java)
            val adapter = moshi.adapter<List<ProductSearchResult>>(type)
            (adapter.fromJson(jsonString) ?: emptyList()).map {
                it.copy(title = it.title.cleanProductTitle())
            }
        } catch (e: Exception) {
            Log.e("GeminiReceiptParser", "Failed to search products", e)
            emptyList()
        }
    }

    suspend fun enrichProduct(productId: String, item: ReceiptItem): ReceiptItem {
        return try {
            val data = hashMapOf(
                "productId" to productId,
                "itemName" to item.itemName,
                "merchantName" to item.merchantName,
                "location_code" to (preferenceManager?.userLocationCode ?: 2840),
                "language_code" to (preferenceManager?.userLanguageCode ?: "en")
            )
            val result = functions.getHttpsCallable("enrichProductWithDataForSeo").call(data).await()
            val resultMap = result.data as? Map<*, *>
            val responseText = resultMap?.get("text") as? String ?: throw Exception("Empty response")
            val jsonString = extractJsonFromResponse(responseText)
            val adapter = moshi.adapter(ParsedItem::class.java)
            val enriched = adapter.fromJson(jsonString) ?: return item.copy(productId = productId, isCorrected = true)

            item.copy(
                productId = productId,
                itemName = enriched.name,
                unitPrice = if (enriched.price > 0) enriched.price else item.unitPrice,
                totalPrice = if (enriched.price > 0) enriched.price else item.totalPrice,
                brand = enriched.brand ?: item.brand,
                isCorrected = true
            )
        } catch (e: Exception) {
            Log.e("GeminiReceiptParser", "Failed to enrich product with productId $productId", e)
            item.copy(productId = productId, isCorrected = true)
        }
    }

    suspend fun parseReceiptImage(bitmaps: List<Bitmap>): Receipt {
        return try {
            val base64Images = bitmaps.map { bitmapToBase64(it) }
            val data = hashMapOf(
                "images" to base64Images,
                "country_iso" to (preferenceManager?.userCountryIso ?: "US"),
                "location_code" to (preferenceManager?.userLocationCode ?: 2840)
            )

            val result = functions
                .getHttpsCallable("parseReceiptWithGemini")
                .call(data)
                .await()

            val resultMap = result.data as? Map<*, *>
            val responseText = resultMap?.get("text") as? String 
                ?: throw Exception("Empty response from Cloud Function")

            val jsonAdapter = moshi.adapter(ParsedReceipt::class.java)
            val parsedData = jsonAdapter.fromJson(extractJsonFromResponse(responseText))
                ?: throw Exception("Failed to parse Gemini JSON response")

            parsedData.toDomainModel()
        } catch (e: Exception) {
            Log.e("GeminiReceiptParser", "Failed to parse receipt image", e)
            throw Exception("Receipt parsing failed: ${e.message}", e)
        }
    }

    suspend fun findMerchantDomain(merchantName: String): String? {
        val localDomain = com.davidkirsch.snapreturn.presentation.ui.utils.MerchantUtils.getMerchantDomain(merchantName)
        if (localDomain != null) return localDomain

        return try {
            val data = hashMapOf(
                "merchantName" to merchantName,
                "countryIso" to (preferenceManager?.userCountryIso ?: "US")
            )
            val result = functions.getHttpsCallable("findMerchantDomainWithGemini").call(data).await()
            val resultMap = result.data as? Map<*, *>
            val responseText = resultMap?.get("text") as? String ?: return null
            val jsonString = extractJsonFromResponse(responseText)
            val domainResult = json.decodeFromString<MerchantDomainResult>(jsonString)
            domainResult.domain?.trim()?.lowercase()
                ?.removePrefix("http://")?.removePrefix("https://")?.removePrefix("www.")?.removeSuffix("/")
                ?.takeIf { it.isNotBlank() && it.contains(".") && !it.contains(" ") }
        } catch (e: Exception) {
            Log.w("GeminiReceiptParser", "Failed to fetch domain for merchant $merchantName", e)
            null
        }
    }

    suspend fun findReturnPolicy(itemName: String, merchantName: String, category: String? = null): PolicyResult {
        return try {
            retryIO(times = 2) {
                val data = hashMapOf(
                    "itemName" to itemName,
                    "merchantName" to merchantName,
                    "countryIso" to (preferenceManager?.userCountryIso ?: "US")
                )
                if (!category.isNullOrBlank()) {
                    data["category"] = category
                }
                val result = functions.getHttpsCallable("findReturnPolicyWithGemini").call(data).await()
                val resultMap = result.data as? Map<*, *>
                val responseText = resultMap?.get("text") as? String ?: throw Exception("Empty response")
                val jsonString = extractJsonFromResponse(responseText)
                json.decodeFromString<PolicyResult>(jsonString)
            }
        } catch (e: Exception) {
            Log.w("GeminiReceiptParser", "Failed to fetch return policy for $itemName after retries", e)
            PolicyResult(returnDays = null, notes = null, confidence = "none", domain = null, verified = false)
        }
    }

    suspend fun findDetailedWarrantyInfo(
        itemName: String,
        brandOrMerchant: String,
        category: String
    ): DetailedWarrantyResult {
        // Keep this in sync with the durableCategories list in
        // ScanViewModel.confirmItemSelection -- that list treats
        // "Accessories" as warranty-eligible (small
        // personal-carry items like watch bands, cases, and sunglasses can
        // very much carry a manufacturer warranty), so this early-exit list
        // must NOT also contain "Accessories", or every Accessories item
        // gets queued for a lookup there only to be silently short-circuited
        // to "no warranty" here without ever reaching the server/Gemini.
        val nonDurable = listOf("Groceries", "Clothing")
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
                statutory_rights_summary = null,
                confidence = "high",
                verified = true
            )
        }

        return try {
            retryIO(times = 2) {
                val data = hashMapOf(
                    "itemName" to itemName,
                    "brandOrMerchant" to brandOrMerchant,
                    "category" to category,
                    "countryIso" to (preferenceManager?.userCountryIso ?: "US")
                )
                val result = functions.getHttpsCallable("findDetailedWarrantyInfoWithGemini").call(data).await()
                val resultMap = result.data as? Map<*, *>
                val responseText = resultMap?.get("text") as? String ?: throw Exception("Empty response")
                val jsonString = extractJsonFromResponse(responseText)
                json.decodeFromString<DetailedWarrantyResult>(jsonString)
            }
        } catch (e: Exception) {
            Log.e("GeminiReceiptParser", "Error fetching detailed warranty for $itemName after retries", e)
            DetailedWarrantyResult(
                warranty_months = null,
                warranty_type = null,
                provider_name = null,
                claim_url = null,
                support_phone = null,
                requirements = emptyList(),
                claim_steps = emptyList(),
                covered_summary = null,
                exclusions_summary = null,
                statutory_rights_summary = null,
                confidence = "none",
                verified = false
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

    private fun normalizeCurrencyCode(rawCurrency: String?, merchantName: String?, userCountryIso: String?): String {
        val raw = rawCurrency?.trim()?.uppercase()
        if (!raw.isNullOrBlank()) {
            when {
                raw == "PHP" || raw == "₱" || raw == "P" || raw.contains("PESO") -> return "PHP"
                raw == "USD" || raw == "$" -> return "USD"
                raw == "EUR" || raw == "€" -> return "EUR"
                raw == "GBP" || raw == "£" -> return "GBP"
                raw == "CAD" || raw == "CA$" || raw == "C$" -> return "CAD"
                raw == "AUD" || raw == "A$" || raw == "AU$" -> return "AUD"
                raw == "JPY" || raw == "¥" -> return "JPY"
                raw == "INR" || raw == "₹" -> return "INR"
                raw == "MXN" || raw == "MX$" -> return "MXN"
                raw == "BRL" || raw == "R$" -> return "BRL"
                raw.length == 3 && raw.all { it.isLetter() } -> return raw
            }
        }

        // Secondary inference: Check if merchant or store name mentions a specific country
        val merchantUpper = merchantName?.uppercase().orEmpty()
        when {
            merchantUpper.contains("PHILIPPINES") || merchantUpper.contains("CEBU") || merchantUpper.contains("MANILA") || merchantUpper.contains("SAVEMORE") -> return "PHP"
            merchantUpper.contains("CANADA") -> return "CAD"
            merchantUpper.contains("UNITED KINGDOM") || merchantUpper.contains(" UK") -> return "GBP"
            merchantUpper.contains("JAPAN") -> return "JPY"
            merchantUpper.contains("AUSTRALIA") -> return "AUD"
            merchantUpper.contains("GERMANY") || merchantUpper.contains("FRANCE") || merchantUpper.contains("SPAIN") || merchantUpper.contains("ITALY") -> return "EUR"
        }

        return com.davidkirsch.snapreturn.data.model.LocationCodeManager.getLocationForIso(userCountryIso).currencyCode
    }

    private fun ParsedReceipt.toDomainModel(): Receipt {
        val merchantNameValue = merchant.takeUnless { it.isNullOrBlank() } ?: "Unknown Merchant"
        val detectedCurrency = normalizeCurrencyCode(currency, merchantNameValue, preferenceManager?.userCountryIso)
        val purchaseDate = parsePurchaseDateOrDefault(purchase_date)
        val isDateFound = purchase_date != null
        val merchantDomain = com.davidkirsch.snapreturn.presentation.ui.utils.MerchantUtils.getMerchantDomain(merchantNameValue)
        val initialFaviconUrl = merchantDomain?.let { "https://www.google.com/s2/favicons?domain=$it&sz=128" }

        val protectionPlanKeywords = listOf("applecare", "protection", "plan", "geek squad", "geeksquad", "squaretrade", "asurion", "allstate", "extended warranty", "warranty")
        val noiseWords = setOf("applecare", "apple", "care", "protection", "plan", "warranty", "geek", "squad", "squaretrade", "asurion", "allstate", "extended", "for", "with", "the", "and", "yr", "year", "yrs", "years", "mo", "month", "months", "pro", "plus", "max", "gen", "generation", "2nd", "3rd", "1st", "4th")

        val protectionPlans = items.filter { item ->
            item.is_protection_plan || protectionPlanKeywords.any { kw -> item.name.contains(kw, ignoreCase = true) }
        }
        val productItems = items.filter { item ->
            !item.is_protection_plan &&
            item.price > 0.0 &&
            protectionPlanKeywords.none { kw -> item.name.contains(kw, ignoreCase = true) }
        }

        val domainItems = productItems.mapIndexed { index, item ->
            val itemReturnDays = item.return_days ?: return_policy_days
            val isPrintedOnReceipt = item.return_days != null || return_policy_days != null
            val returnDeadlineString = itemReturnDays?.let { purchaseDate.plusDays(it.toLong()).toString() }
            val itemNameLower = item.name.lowercase().trim()

            // 1. Check for specific product plan match (e.g. AppleCare for iPhone, Geek Squad for TV)
            var matchingPlan = protectionPlans.firstOrNull { plan ->
                val planTarget = plan.plan_covers_item_name?.lowercase()?.trim()
                if (!planTarget.isNullOrBlank()) {
                    itemNameLower.contains(planTarget) || planTarget.contains(itemNameLower)
                } else {
                    val planNameLower = plan.name.lowercase().trim()
                    val productTypeKeywords = listOf("iphone", "ipad", "macbook", "mac", "airpods", "watch", "tv", "galaxy", "pixel", "laptop", "desktop", "monitor", "camera", "headphone", "headset", "console", "xbox", "playstation", "nintendo", "switch")
                    val matchingType = productTypeKeywords.find { kw -> planNameLower.contains(kw) && itemNameLower.contains(kw) }
                    if (matchingType != null) {
                        true
                    } else {
                        val planTokens = planNameLower.split(" ", "-", "+", "/", ",").map { it.trim() }.filter { it.length > 2 && it !in noiseWords }
                        planTokens.isNotEmpty() && planTokens.any { token -> itemNameLower.contains(token) }
                    }
                }
            }

            // 2. If no specific product match, check for generic store protection plans (e.g. "2-Year Protection Plan")
            if (matchingPlan == null && protectionPlans.isNotEmpty()) {
                val genericPlan = protectionPlans.firstOrNull { plan ->
                    val planTarget = plan.plan_covers_item_name?.lowercase()?.trim()
                    val planNameLower = plan.name.lowercase().trim()
                    val productTypeKeywords = listOf("iphone", "ipad", "macbook", "mac", "airpods", "watch", "tv", "galaxy", "pixel", "laptop", "desktop", "monitor", "camera", "headphone", "headset", "console", "xbox", "playstation", "nintendo", "switch")
                    
                    planTarget.isNullOrBlank() && productTypeKeywords.none { kw -> planNameLower.contains(kw) }
                }

                if (genericPlan != null) {
                    val isEligibleDurable = item.category.lowercase() in listOf("electronics", "home", "jewelry", "accessories", "appliances", "other") && item.price >= 30.0
                    if (isEligibleDurable) {
                        matchingPlan = genericPlan
                    }
                }
            }

            val planDurationMonths = matchingPlan?.warranty_months?.takeIf { it > 0 } ?: 24
            val planName = matchingPlan?.name?.trim()?.ifBlank { null }
                ?: if (merchantNameValue.contains("Apple", ignoreCase = true) || matchingPlan?.name?.contains("AppleCare", ignoreCase = true) == true) "AppleCare+" else "${merchantNameValue} Protection Plan"

            val protectionLayer = if (matchingPlan != null) {
                com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                    type = com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN,
                    providerName = planName,
                    durationMonths = planDurationMonths,
                    startDateString = purchaseDate.toString(),
                    expiryDateString = purchaseDate.plusMonths(planDurationMonths.toLong()).toString(),
                    coversAccidental = true,
                    requirements = listOf("Original Receipt", "Serial Number"),
                    claimSteps = listOf("Visit service desk or contact support", "Present proof of purchase"),
                    coveredSummary = "Covers accidental damage, drops, liquid spills, screen repairs, and hardware defects.",
                    exclusionsSummary = "Excludes loss, theft, and intentional damage."
                )
            } else null

            val finalWarrantyMonths = matchingPlan?.warranty_months ?: item.warranty_months ?: (if (matchingPlan != null) 24 else null)
            val finalWarrantyType = if (matchingPlan != null) "STORE_PLAN" else item.warranty_type

            ReceiptItem(
                id = "${System.nanoTime()}_$index",
                receiptId = "${System.currentTimeMillis()}",
                itemName = item.name.trim(),
                description = null,
                quantity = 1,
                unitPrice = item.price,
                totalPrice = item.price,
                returnDeadlineDateString = returnDeadlineString,
                returnPolicyDays = itemReturnDays,
                returnPolicySource = if (isPrintedOnReceipt) "receipt" else null,
                returnPolicySourceUrl = null,
                factualReturnDate = isPrintedOnReceipt,
                category = item.category,
                notes = if (matchingPlan != null) "Covered by $planName" else null,
                merchantName = merchantNameValue,
                brand = item.brand,
                receiptLineText = item.receipt_line?.trim()?.takeIf { it.isNotEmpty() },
                storeItemNumber = item.item_number?.trim()?.takeIf { it.isNotEmpty() },
                merchantFaviconUrl = initialFaviconUrl,
                purchaseDateString = purchaseDate.toString(),
                hasWarranty = (finalWarrantyMonths != null && finalWarrantyMonths > 0) || matchingPlan != null,
                warrantyMonths = finalWarrantyMonths ?: 0,
                warrantyExpiryDateString = if (finalWarrantyMonths != null && finalWarrantyMonths > 0) purchaseDate.plusMonths(finalWarrantyMonths.toLong()).toString() else null,
                warrantyType = finalWarrantyType,
                warrantyProviderName = if (matchingPlan != null) planName else item.brand ?: merchantNameValue,
                coverageLayers = listOfNotNull(protectionLayer),
                paymentMethod = payment_method,
                currency = detectedCurrency,
                createdAt = System.currentTimeMillis()
            )
        }

        val calculatedTotal = total_amount ?: items.sumOf { it.price }
        val finalReturnPolicy = if (return_policy_days != null) "Return within $return_policy_days days" else "Unknown policy"

        return Receipt(
            id = "${System.currentTimeMillis()}",
            merchantName = merchantNameValue,
            merchantAddress = merchant_address?.trim()?.takeIf { it.isNotEmpty() },
            purchaseDateString = purchaseDate.toString(),
            totalAmount = calculatedTotal,
            items = domainItems.ifEmpty { 
                if (items.isNotEmpty()) {
                    items.map { item ->
                        val itemReturnDays = item.return_days ?: return_policy_days
                        val isPrintedOnReceipt = item.return_days != null || return_policy_days != null
                        val returnDeadlineString = itemReturnDays?.let { purchaseDate.plusDays(it.toLong()).toString() }
                        ReceiptItem(
                            id = "${System.nanoTime()}",
                            receiptId = "${System.currentTimeMillis()}",
                            itemName = item.name.trim(),
                            description = null,
                            quantity = 1,
                            unitPrice = item.price,
                            totalPrice = item.price,
                            returnDeadlineDateString = returnDeadlineString,
                            returnPolicyDays = itemReturnDays,
                            returnPolicySource = if (isPrintedOnReceipt) "receipt" else null,
                            returnPolicySourceUrl = null,
                            factualReturnDate = isPrintedOnReceipt,
                            category = item.category,
                            notes = null,
                            merchantName = merchantNameValue,
                            brand = item.brand,
                            receiptLineText = item.receipt_line?.trim()?.takeIf { it.isNotEmpty() },
                            storeItemNumber = item.item_number?.trim()?.takeIf { it.isNotEmpty() },
                            merchantFaviconUrl = initialFaviconUrl,
                            purchaseDateString = purchaseDate.toString(),
                            hasWarranty = item.warranty_months != null && item.warranty_months > 0,
                            warrantyMonths = item.warranty_months ?: 0,
                            warrantyExpiryDateString = if (item.warranty_months != null && item.warranty_months > 0) purchaseDate.plusMonths(item.warranty_months.toLong()).toString() else null,
                            warrantyType = item.warranty_type,
                            paymentMethod = payment_method,
                            currency = detectedCurrency,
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
            currency = detectedCurrency,
            merchantFaviconUrl = initialFaviconUrl,
            createdAt = System.currentTimeMillis()
        )
    }
}

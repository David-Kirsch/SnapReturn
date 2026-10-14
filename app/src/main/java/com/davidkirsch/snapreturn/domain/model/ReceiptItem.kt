package com.davidkirsch.snapreturn.domain.model

import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.PropertyName
import java.time.LocalDate

enum class CoverageType {
    RETAILER_RETURN,
    STORE_PROTECTION_PLAN,
    MANUFACTURER_LIMITED,
    CREDIT_CARD_EXTENDED,
    CREDIT_CARD_PURCHASE_PROTECTION
}

data class CoverageLayer(
    val type: CoverageType = CoverageType.RETAILER_RETURN,
    val providerName: String = "",
    val durationMonths: Int = 0,
    val startDateString: String = LocalDate.now().toString(),
    val expiryDateString: String = LocalDate.now().toString(),
    val claimPortalUrl: String? = null,
    val supportPhone: String? = null,
    val coversAccidental: Boolean = false,
    val requirements: List<String> = emptyList(),
    val claimSteps: List<String> = emptyList(),
    val coveredSummary: String? = null,
    val exclusionsSummary: String? = null
) {
    @get:Exclude
    val startDate: LocalDate
        get() = try { LocalDate.parse(startDateString) } catch (e: Exception) { LocalDate.now() }

    @get:Exclude
    val expiryDate: LocalDate
        get() = try { LocalDate.parse(expiryDateString) } catch (e: Exception) { LocalDate.now() }
}

sealed interface CoverageStatus {
    data class StoreReturnWindowActive(val expiry: LocalDate) : CoverageStatus
    data class PrimaryStorePlanActive(val provider: String, val expiry: LocalDate, val coversAccidental: Boolean) : CoverageStatus
    data class ManufacturerWarrantyActive(val provider: String, val expiry: LocalDate, val coversAccidental: Boolean) : CoverageStatus
    data class CreditCardExtendedActive(val provider: String, val expiry: LocalDate, val requiresOemDenial: Boolean) : CoverageStatus
    data class CreditCardPurchaseProtectionActive(val provider: String, val expiry: LocalDate, val coversAccidental: Boolean) : CoverageStatus
    data object Returned : CoverageStatus
    data object Expired : CoverageStatus
}

/**
 * Domain model representing a single line item from a receipt.
 */
data class ReceiptItem(
    val id: String = "",
    val receiptId: String = "",
    val itemName: String = "",
    val description: String? = null,
    val quantity: Int = 1,
    val unitPrice: Double = 0.0,
    val totalPrice: Double = 0.0,
    val returnDeadlineDateString: String? = null,
    val returnPolicyDays: Int? = null,
    val returnPolicySource: String? = null,
    val returnPolicySourceUrl: String? = null,
    val statutoryRightsSummary: String? = null,
    @get:PropertyName("returnPolicyVerified")
    val returnPolicyVerified: Boolean = false,
    val category: String = "Other",
    val originalCategory: String? = null,
    val notes: String? = null,
    val imageUri: String? = null,
    val barcodeValue: String? = null,
    val barcodeFormat: String? = null,
    val confidence: String? = null,
    @get:PropertyName("isDeadlineManuallyEdited")
    val isDeadlineManuallyEdited: Boolean = false,
    val merchantName: String = "",
    val brand: String? = null,
    val purchaseDateString: String = LocalDate.now().toString(),
    val calendarEventId: Long? = null,
    @get:PropertyName("isReturned")
    val isReturned: Boolean = false,
    val returnedAt: Long? = null,
    val factualReturnDate: Boolean = false,
    @get:PropertyName("isCorrected")
    val isCorrected: Boolean = false,

    // --- Actionable Warranty Fields ---
    @get:PropertyName("hasWarranty")
    val hasWarranty: Boolean = false,
    val warrantyMonths: Int = 0,
    val warrantyExpiryDateString: String? = null,
    val warrantyType: String? = null, // "MANUFACTURER", "STORE_PLAN", "NONE"
    val warrantyProviderName: String? = null,
    val claimPortalUrl: String? = null,
    val supportPhone: String? = null,
    val requiredForClaim: List<String> = emptyList(),
    val claimSteps: List<String> = emptyList(),
    val whatIsCovered: String? = "Covers hardware failure, mechanical defects, and parts & labor.",
    val whatIsExcluded: String? = "Excludes accidental drops, liquid submersion, and cosmetic wear.",
    val coverageLayers: List<CoverageLayer> = emptyList(),
    // User's manual pick of which currently-active coverage layer to treat
    // as primary, as a CoverageType name (e.g. "CREDIT_CARD_PURCHASE_PROTECTION").
    // Null means auto-select by priority. See determineActiveCoverage().
    val preferredPrimaryCoverageType: String? = null,
    @get:PropertyName("isWarrantyManuallyEdited")
    val isWarrantyManuallyEdited: Boolean = false,
    val serialNumber: String? = null,
    val paymentMethod: String? = null,
    val priceTrackingActive: Boolean = true,
    val priceTrackingUntil: Long? = null,
    val merchantFaviconUrl: String? = null,
    val stockImageUrl: String = "",
    val lastAlertedPrice: Double? = null,
    val lastAlertedMerchant: String? = null,
    val lastAlertedUrl: String? = null,
    @get:PropertyName("lastAlertedListingsJson")
    val lastAlertedListingsJson: String? = null,
    @get:PropertyName("marketListings")
    val marketListings: List<PriceDropListing> = emptyList(),
    val productId: String? = null,
    val blacklistedProductIds: List<String> = emptyList(),
    // The item's line exactly as printed on the receipt ("BTS SOLO BUDS WHT"),
    // and the store's own item number / UPC when the receipt prints one. Used
    // server-side to work out which product this is before tracking it.
    val receiptLineText: String? = null,
    val storeItemNumber: String? = null,
    // Product-matching state, set by the server after a scan:
    // "matching", "matched" (tracked automatically), "needs_confirmation"
    // (pendingMatchJson holds the suggested product), "not_found",
    // "confirmed" (the user picked or confirmed the product). Null for items
    // scanned before matching existed.
    val matchStatus: String? = null,
    val pendingMatchJson: String? = null,
    val currency: String = "USD",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    @get:Exclude
    val returnDeadlineDate: LocalDate?
        get() = returnDeadlineDateString?.let { try { LocalDate.parse(it) } catch (e: Exception) { null } }

    /**
     * Whether a price-drop check is still worth running for this item: the return
     * deadline (if known) hasn't passed and the item isn't already marked returned.
     * Mirrors the backend's `isWithinReturnWindow` gate in processUserPrices --
     * a price drop only helps if the item can still be returned/rebought or
     * price-matched, so a receipt scanned well after its return window closed
     * (or an item already marked returned) shouldn't trigger checkSingleProductPrice
     * just because the user is PRO or has temporary tracking active. An unknown
     * deadline (not yet computed) doesn't block -- only a deadline we know has
     * actually passed does.
     */
    @get:Exclude
    val isWithinReturnWindow: Boolean
        get() {
            if (isReturned) return false
            val deadline = returnDeadlineDate ?: return true
            return !deadline.isBefore(LocalDate.now())
        }

    @get:Exclude
    val purchaseDate: LocalDate
        get() = try { LocalDate.parse(purchaseDateString) } catch (e: Exception) { LocalDate.now() }

    @get:Exclude
    val warrantyExpiryDate: LocalDate?
        get() = warrantyExpiryDateString?.let { try { LocalDate.parse(it) } catch (e: Exception) { null } }

    /**
     * Dynamically anchors start and expiry dates to [purchaseDate] to prevent stale dates.
     * Ensures retailer return window, warranty, and card layers are properly represented.
     */
    fun getCalculatedCoverageLayers(): List<CoverageLayer> {
        val resultLayers = mutableListOf<CoverageLayer>()

        // 1. Retailer Return Window Layer
        if (returnPolicyDays != null && returnPolicyDays >= 0 && returnDeadlineDateString != null) {
            val existingReturn = coverageLayers.find { it.type == CoverageType.RETAILER_RETURN }
            val returnLayer = (existingReturn ?: CoverageLayer(
                type = CoverageType.RETAILER_RETURN,
                providerName = merchantName,
                durationMonths = 0,
                coversAccidental = true,
                requirements = listOf("Original Receipt", "Original Packaging"),
                claimSteps = listOf("Bring item and receipt to store", "Request full refund or exchange")
            )).copy(
                providerName = existingReturn?.providerName?.takeIf { it.isNotBlank() } ?: merchantName,
                startDateString = purchaseDateString,
                expiryDateString = returnDeadlineDateString
            )
            resultLayers.add(returnLayer)
        }

        // 2. Store Protection Plan / AppleCare+ Layer
        val storePlan = coverageLayers.find { it.type == CoverageType.STORE_PROTECTION_PLAN }
        if (storePlan != null || warrantyType == "STORE_PLAN") {
            val defaultPlanName = if (merchantName.contains("Apple", ignoreCase = true)) "AppleCare+" else "${merchantName} Protection Plan"
            val planName = storePlan?.providerName.takeIf { !it.isNullOrBlank() }
                ?: warrantyProviderName.takeIf { !it.isNullOrBlank() && warrantyType == "STORE_PLAN" }
                ?: defaultPlanName
            val planMonths = if (storePlan != null && storePlan.durationMonths > 0) storePlan.durationMonths else if (warrantyMonths > 0) warrantyMonths else 24

            val planLayer = (storePlan ?: CoverageLayer(
                type = CoverageType.STORE_PROTECTION_PLAN,
                providerName = planName,
                durationMonths = planMonths,
                claimPortalUrl = claimPortalUrl,
                supportPhone = supportPhone,
                coversAccidental = true,
                requirements = requiredForClaim.ifEmpty { listOf("Original Receipt", "Serial Number") },
                claimSteps = claimSteps.ifEmpty { listOf("Contact provider or visit service desk", "Present proof of purchase") },
                coveredSummary = whatIsCovered ?: "Covers accidental damage, drops, liquid spills, screen repairs, and hardware defects.",
                exclusionsSummary = whatIsExcluded ?: "Loss, theft, and intentional damage."
            )).copy(
                providerName = planName,
                durationMonths = planMonths,
                startDateString = purchaseDateString,
                expiryDateString = purchaseDate.plusMonths(planMonths.toLong()).toString()
            )
            resultLayers.add(planLayer)
        }

        // 3. Manufacturer Warranty Layer
        val mfrPlan = coverageLayers.find { it.type == CoverageType.MANUFACTURER_LIMITED }
        val mfrMonths = if (mfrPlan != null && mfrPlan.durationMonths > 0) {
            mfrPlan.durationMonths
        } else if (warrantyType == "MANUFACTURER" && warrantyMonths > 0) {
            warrantyMonths
        } else if (hasWarranty && warrantyMonths > 0 && warrantyType != "STORE_PLAN") {
            warrantyMonths
        } else 0

        if (mfrPlan != null || mfrMonths > 0) {
            val provider = mfrPlan?.providerName.takeIf { !it.isNullOrBlank() }
                ?: (if (warrantyType == "MANUFACTURER") warrantyProviderName else null).takeIf { !it.isNullOrBlank() }
                ?: brand.takeIf { !it.isNullOrBlank() }
                ?: merchantName

            val effectiveMfrMonths = if (mfrMonths > 0) mfrMonths else 12

            val mfrLayer = (mfrPlan ?: CoverageLayer(
                type = CoverageType.MANUFACTURER_LIMITED,
                providerName = provider,
                durationMonths = effectiveMfrMonths,
                claimPortalUrl = claimPortalUrl,
                supportPhone = supportPhone,
                coversAccidental = false,
                requirements = requiredForClaim,
                claimSteps = claimSteps,
                coveredSummary = whatIsCovered ?: "Hardware failure, defects in materials and workmanship.",
                exclusionsSummary = whatIsExcluded ?: "Accidental damage, liquid submersion, drops."
            )).copy(
                providerName = provider,
                durationMonths = effectiveMfrMonths,
                startDateString = purchaseDateString,
                expiryDateString = purchaseDate.plusMonths(effectiveMfrMonths.toLong()).toString()
            )
            resultLayers.add(mfrLayer)
        }

        // 3. Additional layers (e.g. Credit Card Extended, Purchase Protection)
        val otherLayers = coverageLayers.filter {
            it.type != CoverageType.RETAILER_RETURN &&
            it.type != CoverageType.MANUFACTURER_LIMITED &&
            it.type != CoverageType.STORE_PROTECTION_PLAN
        }.filter { layer ->
            if (!hasWarranty && layer.type == CoverageType.CREDIT_CARD_EXTENDED) false else true
        }.map { layer ->
            when (layer.type) {
                CoverageType.CREDIT_CARD_EXTENDED -> {
                    val effectiveStart = purchaseDate.plusMonths(mfrMonths.toLong())
                    layer.copy(
                        startDateString = effectiveStart.toString(),
                        expiryDateString = effectiveStart.plusMonths(layer.durationMonths.toLong()).toString()
                    )
                }
                // Purchase protection's window is a fixed number of days from
                // the purchase date (varies per card network/tier), already
                // computed correctly by CardBenefitRepository.buildCoverageLayers
                // -- unlike CREDIT_CARD_EXTENDED, it doesn't depend on mfrMonths,
                // so it's left as stored rather than recomputed with a hardcoded window.
                else -> layer
            }
        }

        resultLayers.addAll(otherLayers)

        // Return sorted by priority then start date to ensure logical UI order
        return resultLayers.sortedWith(compareBy({ 
            when(it.type) {
                CoverageType.RETAILER_RETURN -> 1
                CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> 2
                CoverageType.STORE_PROTECTION_PLAN -> 3
                CoverageType.MANUFACTURER_LIMITED -> 4
                CoverageType.CREDIT_CARD_EXTENDED -> 5
            }
        }, { it.startDate }))
    }

    /**
     * Determines which coverage is the primary active layer for [currentDate].
     *
     * When more than one layer is active at once (e.g. a store protection
     * plan and a credit card's purchase protection both cover the item
     * today), [preferredPrimaryCoverageType] -- set by the user picking
     * "file through this instead" on an overlapping layer -- wins over the
     * default priority order below. It only applies while that layer is
     * still actually active; once its window closes, this silently falls
     * back to auto-selecting by priority again rather than pointing at a
     * layer that's no longer in effect.
     */
    fun determineActiveCoverage(currentDate: LocalDate = LocalDate.now()): CoverageStatus {
        if (isReturned) return CoverageStatus.Returned

        val layers = getCalculatedCoverageLayers()

        fun priority(type: CoverageType) = when (type) {
            CoverageType.RETAILER_RETURN -> 1
            CoverageType.STORE_PROTECTION_PLAN -> 2
            CoverageType.MANUFACTURER_LIMITED -> 3
            CoverageType.CREDIT_CARD_EXTENDED -> 4
            CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> 5
        }

        val activeLayers = layers
            .filter { !currentDate.isBefore(it.startDate) && !currentDate.isAfter(it.expiryDate) }
            .sortedBy { priority(it.type) }

        if (activeLayers.isEmpty()) return CoverageStatus.Expired

        val preferredType = preferredPrimaryCoverageType?.let { name ->
            try { CoverageType.valueOf(name) } catch (e: IllegalArgumentException) { null }
        }
        val chosen = activeLayers.find { it.type == preferredType } ?: activeLayers.first()

        return when (chosen.type) {
            CoverageType.RETAILER_RETURN -> CoverageStatus.StoreReturnWindowActive(chosen.expiryDate)
            CoverageType.STORE_PROTECTION_PLAN -> CoverageStatus.PrimaryStorePlanActive(
                provider = chosen.providerName,
                expiry = chosen.expiryDate,
                coversAccidental = chosen.coversAccidental
            )
            CoverageType.MANUFACTURER_LIMITED -> CoverageStatus.ManufacturerWarrantyActive(
                provider = chosen.providerName,
                expiry = chosen.expiryDate,
                coversAccidental = chosen.coversAccidental
            )
            CoverageType.CREDIT_CARD_EXTENDED -> CoverageStatus.CreditCardExtendedActive(
                provider = chosen.providerName,
                expiry = chosen.expiryDate,
                requiresOemDenial = true
            )
            CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> CoverageStatus.CreditCardPurchaseProtectionActive(
                provider = chosen.providerName,
                expiry = chosen.expiryDate,
                coversAccidental = true // Usually covers damage/theft
            )
        }
    }
}

/**
 * A single logged instance of a price drop actually being detected for an
 * item, used to build real weekly/monthly/yearly/lifetime savings history on
 * the Insights screen (as opposed to PriceDropInfo below, which only ever
 * reflects the current live state of one item). Written once per drop by
 * SyncManager.maybeLogPriceDropSavings -- see that function and
 * PriceDropSavingsEventEntity for why this is never recomputed retroactively.
 */
data class PriceDropSavingsEvent(
    val id: Long = 0,
    val itemId: Long,
    val itemName: String,
    val merchantName: String,
    val category: String,
    val originalPrice: Double,
    val newPrice: Double,
    val amountSaved: Double,
    val currency: String,
    val detectedAt: Long
)

/**
 * Data class representing a price drop alert for a specific item.
 */
data class PriceDropInfo(
    val receiptId: String,
    val itemId: String,
    val cheaperPrice: Double,
    val merchantName: String,
    val shoppingUrl: String,
    val listingsJson: String? = null
)

/**
 * Represents a single product listing for price drop alerts.
 */
data class PriceDropListing(
    @com.squareup.moshi.Json(name = "price")
    @get:PropertyName("price")
    val price: Double = 0.0,
    @com.squareup.moshi.Json(name = "seller")
    @get:PropertyName("seller")
    val seller: String = "",
    @com.squareup.moshi.Json(name = "shopping_url")
    @get:PropertyName("shopping_url")
    val shopping_url: String = ""
) {
    companion object {
        fun parseListingsJson(json: String?): List<PriceDropListing> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val moshi = com.squareup.moshi.Moshi.Builder()
                    .add(PriceDropListingJsonAdapter())
                    .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                    .build()
                val type = com.squareup.moshi.Types.newParameterizedType(
                    List::class.java,
                    PriceDropListing::class.java
                )
                moshi.adapter<List<PriceDropListing>>(type).fromJson(json) ?: emptyList()
            } catch (e: Exception) {
                android.util.Log.e("PriceDropListing", "Failed to parse listingsJson", e)
                emptyList()
            }
        }
    }
}

class PriceDropListingJsonAdapter {
    @com.squareup.moshi.FromJson
    fun fromJson(reader: com.squareup.moshi.JsonReader): PriceDropListing {
        var price = 0.0
        var seller = ""
        var shoppingUrl = ""

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "price", "total_price" -> {
                    price = try {
                        reader.nextDouble()
                    } catch (_: Exception) {
                        reader.nextString().toDoubleOrNull() ?: 0.0
                    }
                }
                "seller", "seller_name", "merchant" -> {
                    seller = try { reader.nextString() } catch (_: Exception) { "" }
                }
                "shopping_url", "url", "link" -> {
                    shoppingUrl = try { reader.nextString() } catch (_: Exception) { "" }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return PriceDropListing(price = price, seller = seller, shopping_url = shoppingUrl)
    }

    @com.squareup.moshi.ToJson
    fun toJson(writer: com.squareup.moshi.JsonWriter, value: PriceDropListing?) {
        if (value == null) {
            writer.nullValue()
            return
        }
        writer.beginObject()
        writer.name("price").value(value.price)
        writer.name("seller").value(value.seller)
        writer.name("shopping_url").value(value.shopping_url)
        writer.endObject()
    }
}

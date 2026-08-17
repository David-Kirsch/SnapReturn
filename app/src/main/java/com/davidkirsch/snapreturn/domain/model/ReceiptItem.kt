package com.davidkirsch.snapreturn.domain.model

import java.time.LocalDate

enum class CoverageType {
    RETAILER_RETURN,
    STORE_PROTECTION_PLAN,
    MANUFACTURER_LIMITED,
    CREDIT_CARD_EXTENDED,
    CREDIT_CARD_PURCHASE_PROTECTION
}

data class CoverageLayer(
    val type: CoverageType,
    val providerName: String,
    val durationMonths: Int,
    val startDate: LocalDate,
    val expiryDate: LocalDate,
    val claimPortalUrl: String? = null,
    val supportPhone: String? = null,
    val coversAccidental: Boolean = false,
    val requirements: List<String> = emptyList(),
    val claimSteps: List<String> = emptyList(),
    val coveredSummary: String? = null,
    val exclusionsSummary: String? = null
)

sealed interface CoverageStatus {
    data class StoreReturnWindowActive(val expiry: LocalDate) : CoverageStatus
    data class PrimaryStorePlanActive(val provider: String, val expiry: LocalDate, val coversAccidental: Boolean) : CoverageStatus
    data class ManufacturerWarrantyActive(val provider: String, val expiry: LocalDate, val coversAccidental: Boolean) : CoverageStatus
    data class CreditCardExtendedActive(val provider: String, val expiry: LocalDate, val requiresOemDenial: Boolean) : CoverageStatus
    data object Expired : CoverageStatus
}

/**
 * Domain model representing a single line item from a receipt.
 */
data class ReceiptItem(
    val id: String,
    val receiptId: String,
    val itemName: String,
    val description: String?,
    val quantity: Int,
    val unitPrice: Double,
    val totalPrice: Double,
    val returnDeadlineDate: LocalDate,
    val returnPolicyDays: Int,
    val category: String = "Other",
    val originalCategory: String? = null,
    val notes: String?,
    val imageUri: String? = null,
    val barcodeValue: String? = null,
    val barcodeFormat: String? = null,
    val confidence: String? = null,
    val isDeadlineManuallyEdited: Boolean = false,
    val merchantName: String = "",
    val brand: String? = null,
    val purchaseDate: LocalDate = LocalDate.now(),
    val calendarEventId: Long? = null,
    val isReturned: Boolean = false,
    val returnedAt: Long? = null,

    // --- Actionable Warranty Fields ---
    val hasWarranty: Boolean = false,
    val warrantyMonths: Int = 0,
    val warrantyExpiryDate: LocalDate? = null,
    val warrantyType: String? = null, // "MANUFACTURER", "STORE_PLAN", "NONE"
    val warrantyProviderName: String? = null,
    val claimPortalUrl: String? = null,
    val supportPhone: String? = null,
    val requiredForClaim: List<String> = emptyList(),
    val claimSteps: List<String> = emptyList(),
    val whatIsCovered: String? = "Covers hardware failure, mechanical defects, and parts & labor.",
    val whatIsExcluded: String? = "Excludes accidental drops, liquid submersion, and cosmetic wear.",
    val coverageLayers: List<CoverageLayer> = emptyList(),
    val isWarrantyManuallyEdited: Boolean = false,
    val serialNumber: String? = null,
    val paymentMethod: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    /**
     * Dynamically anchors start and expiry dates to [purchaseDate] to prevent stale dates.
     */
    fun getCalculatedCoverageLayers(): List<CoverageLayer> {
        if (coverageLayers.isEmpty()) {
            val returnLayer = if (returnPolicyDays >= 0) {
                CoverageLayer(
                    type = CoverageType.RETAILER_RETURN,
                    providerName = merchantName,
                    durationMonths = 0,
                    startDate = purchaseDate,
                    expiryDate = returnDeadlineDate,
                    coversAccidental = true,
                    requirements = listOf("Original Receipt", "Original Packaging"),
                    claimSteps = listOf("Bring item and receipt to store", "Request full refund or exchange")
                )
            } else null

            val mfrLayer = if (hasWarranty && warrantyMonths > 0) {
                CoverageLayer(
                    type = if (warrantyType == "STORE_PLAN") CoverageType.STORE_PROTECTION_PLAN else CoverageType.MANUFACTURER_LIMITED,
                    providerName = warrantyProviderName ?: merchantName,
                    durationMonths = warrantyMonths,
                    startDate = purchaseDate,
                    expiryDate = purchaseDate.plusMonths(warrantyMonths.toLong()),
                    claimPortalUrl = claimPortalUrl,
                    supportPhone = supportPhone,
                    coversAccidental = warrantyType == "STORE_PLAN",
                    requirements = requiredForClaim,
                    claimSteps = claimSteps,
                    coveredSummary = whatIsCovered,
                    exclusionsSummary = whatIsExcluded
                )
            } else null

            return listOfNotNull(returnLayer, mfrLayer)
        }

        val mfrPlan = coverageLayers.find { it.type == CoverageType.MANUFACTURER_LIMITED }
        val mfrMonths = (if (warrantyType == "MANUFACTURER") warrantyMonths else mfrPlan?.durationMonths ?: 0).coerceAtLeast(0)

        val filteredLayers = if (!hasWarranty) {
            // If user opted out of tracking, filter out core warranty layers
            coverageLayers.filter { 
                it.type != CoverageType.MANUFACTURER_LIMITED && 
                it.type != CoverageType.STORE_PROTECTION_PLAN &&
                it.type != CoverageType.CREDIT_CARD_EXTENDED
            }
        } else coverageLayers

        val mappedLayers = filteredLayers.map { layer ->
            when (layer.type) {
                CoverageType.RETAILER_RETURN -> layer.copy(
                    startDate = purchaseDate,
                    expiryDate = returnDeadlineDate
                )
                CoverageType.STORE_PROTECTION_PLAN -> layer.copy(
                    startDate = purchaseDate,
                    expiryDate = purchaseDate.plusMonths(layer.durationMonths.toLong())
                )
                CoverageType.MANUFACTURER_LIMITED -> layer.copy(
                    startDate = purchaseDate,
                    expiryDate = purchaseDate.plusMonths(layer.durationMonths.toLong())
                )
                CoverageType.CREDIT_CARD_EXTENDED -> {
                    // Per user clarification: CC extension starts immediately after Manufacturer ends
                    val effectiveStart = purchaseDate.plusMonths(mfrMonths.toLong())
                    layer.copy(
                        startDate = effectiveStart,
                        expiryDate = effectiveStart.plusMonths(layer.durationMonths.toLong())
                    )
                }
                CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> layer.copy(
                    startDate = purchaseDate,
                    expiryDate = purchaseDate.plusDays(90)
                )
            }
        }

        // Return sorted by priority then start date to ensure logical UI order
        return mappedLayers.sortedWith(compareBy({ 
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
     */
    fun determineActiveCoverage(currentDate: LocalDate = LocalDate.now()): CoverageStatus {
        val layers = getCalculatedCoverageLayers()

        // Check explicit coverage layers in priority order
        val sortedLayers = layers.sortedBy { 
            when (it.type) {
                CoverageType.RETAILER_RETURN -> 1
                CoverageType.STORE_PROTECTION_PLAN -> 2
                CoverageType.MANUFACTURER_LIMITED -> 3
                CoverageType.CREDIT_CARD_EXTENDED -> 4
                CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> 5
            }
        }

        for (layer in sortedLayers) {
            val isReturnLayer = layer.type == CoverageType.RETAILER_RETURN
            
            // Skip return window if item is already marked as returned
            if (isReturnLayer && isReturned) continue
            
            if (!currentDate.isBefore(layer.startDate) && !currentDate.isAfter(layer.expiryDate)) {
                return when (layer.type) {
                    CoverageType.RETAILER_RETURN -> CoverageStatus.StoreReturnWindowActive(layer.expiryDate)
                    CoverageType.STORE_PROTECTION_PLAN -> CoverageStatus.PrimaryStorePlanActive(
                        provider = layer.providerName,
                        expiry = layer.expiryDate,
                        coversAccidental = layer.coversAccidental
                    )
                    CoverageType.MANUFACTURER_LIMITED -> CoverageStatus.ManufacturerWarrantyActive(
                        provider = layer.providerName,
                        expiry = layer.expiryDate,
                        coversAccidental = layer.coversAccidental
                    )
                    CoverageType.CREDIT_CARD_EXTENDED -> CoverageStatus.CreditCardExtendedActive(
                        provider = layer.providerName,
                        expiry = layer.expiryDate,
                        requiresOemDenial = true
                    )
                    CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> CoverageStatus.PrimaryStorePlanActive(
                        provider = layer.providerName,
                        expiry = layer.expiryDate,
                        coversAccidental = true // Usually covers damage/theft
                    )
                }
            }
        }

        return CoverageStatus.Expired
    }
}
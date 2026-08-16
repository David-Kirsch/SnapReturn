package com.snapreturn.app.domain.model

import java.time.LocalDate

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
    val whatIsCovered: String? = null,
    val whatIsExcluded: String? = null,
    val serialNumber: String? = null,

    // --- Overlapping Coverage Hierarchy ---
    val coverageLayers: List<CoverageLayer> = emptyList(),

    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun determineActiveCoverage(currentDate: LocalDate = LocalDate.now()): CoverageStatus {
        // 1. Within return window? (Priority 1)
        if (!currentDate.isAfter(returnDeadlineDate) && !isReturned) {
            return CoverageStatus.StoreReturnWindowActive(returnDeadlineDate)
        }

        // Check explicit coverage layers
        val sortedLayers = coverageLayers.sortedBy { 
            when (it.type) {
                CoverageType.STORE_PROTECTION_PLAN -> 1
                CoverageType.MANUFACTURER_LIMITED -> 2
                CoverageType.CREDIT_CARD_EXTENDED -> 3
                CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> 4
                else -> 5
            }
        }

        for (layer in sortedLayers) {
            if (!currentDate.isBefore(layer.startDate) && !currentDate.isAfter(layer.expiryDate)) {
                return when (layer.type) {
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
                    else -> continue
                }
            }
        }

        return CoverageStatus.Expired
    }
}

data class CoverageLayer(
    val type: CoverageType,
    val providerName: String,
    val durationMonths: Int,
    val startDate: LocalDate,
    val expiryDate: LocalDate,
    val claimPortalUrl: String?,
    val supportPhone: String?,
    val coversAccidental: Boolean,
    val requirements: List<String>,
    val claimSteps: List<String>,
    val coveredSummary: String? = null,
    val exclusionsSummary: String? = null
)

enum class CoverageType {
    RETAILER_RETURN,
    STORE_PROTECTION_PLAN,
    MANUFACTURER_LIMITED,
    CREDIT_CARD_EXTENDED,
    CREDIT_CARD_PURCHASE_PROTECTION
}

sealed class CoverageStatus {
    object Expired : CoverageStatus()
    data class StoreReturnWindowActive(val expiry: LocalDate) : CoverageStatus()
    data class PrimaryStorePlanActive(val provider: String, val expiry: LocalDate, val coversAccidental: Boolean) : CoverageStatus()
    data class ManufacturerWarrantyActive(val provider: String, val expiry: LocalDate, val coversAccidental: Boolean) : CoverageStatus()
    data class CreditCardExtendedActive(val provider: String, val expiry: LocalDate, val requiresOemDenial: Boolean) : CoverageStatus()
}

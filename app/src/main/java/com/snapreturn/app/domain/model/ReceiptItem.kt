package com.snapreturn.app.domain.model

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

        val storePlan = coverageLayers.find { it.type == CoverageType.STORE_PROTECTION_PLAN }
        val mfrPlan = coverageLayers.find { it.type == CoverageType.MANUFACTURER_LIMITED }
        val primaryMonths = maxOf(
            warrantyMonths,
            storePlan?.durationMonths ?: 0,
            mfrPlan?.durationMonths ?: 0
        )

        return coverageLayers.map { layer ->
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
                    val effectiveStart = purchaseDate.plusMonths(primaryMonths.toLong())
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
    }

    /**
     * Determines which coverage is the primary active layer for [currentDate].
     */
    fun determineActiveCoverage(currentDate: LocalDate = LocalDate.now()): CoverageStatus {
        val layers = getCalculatedCoverageLayers()

        // 1. Retailer Return Window
        if (!isReturned && !currentDate.isAfter(returnDeadlineDate) && returnPolicyDays >= 0) {
            return CoverageStatus.StoreReturnWindowActive(returnDeadlineDate)
        }

        // 2. Paid Store Protection Plan
        val storePlan = layers.find { it.type == CoverageType.STORE_PROTECTION_PLAN }
        if (storePlan != null && !currentDate.isBefore(storePlan.startDate) && !currentDate.isAfter(storePlan.expiryDate)) {
            return CoverageStatus.PrimaryStorePlanActive(
                provider = storePlan.providerName,
                expiry = storePlan.expiryDate,
                coversAccidental = storePlan.coversAccidental
            )
        }

        // 3. Manufacturer Limited Warranty
        val mfrPlan = layers.find { it.type == CoverageType.MANUFACTURER_LIMITED }
        if (mfrPlan != null && !currentDate.isBefore(mfrPlan.startDate) && !currentDate.isAfter(mfrPlan.expiryDate)) {
            return CoverageStatus.ManufacturerWarrantyActive(
                provider = mfrPlan.providerName,
                expiry = mfrPlan.expiryDate,
                coversAccidental = mfrPlan.coversAccidental
            )
        }

        // 4. Credit Card Extended Warranty
        val cardPlan = layers.find { it.type == CoverageType.CREDIT_CARD_EXTENDED }
        if (cardPlan != null && !currentDate.isBefore(cardPlan.startDate) && !currentDate.isAfter(cardPlan.expiryDate)) {
            return CoverageStatus.CreditCardExtendedActive(
                provider = cardPlan.providerName,
                expiry = cardPlan.expiryDate,
                requiresOemDenial = true
            )
        }

        return CoverageStatus.Expired
    }
}
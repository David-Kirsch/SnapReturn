package com.davidkirsch.snapreturn.presentation.utils

import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.CoverageLayer
import com.davidkirsch.snapreturn.domain.model.CoverageType
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.domain.usecase.UpdateReceiptItemUseCase
import javax.inject.Inject

/**
 * Shared warranty-refresh logic used after a product re-match (e.g. when the
 * user corrects/enriches an item with a different matched product). Looks up
 * fresh manufacturer-warranty info for [ReceiptItem] and persists it, folding
 * in the existing return-window coverage layer.
 *
 * This is a plain helper (not a ViewModel) so it can be shared by any
 * ViewModel that needs to trigger a warranty refresh as a side effect of its
 * own work (currently PriceTrackingViewModel, after correctAndEnrichItem)
 * without those ViewModels needing to depend on each other. Callers don't
 * need to update their own selection/UI state afterward: persisting through
 * [updateReceiptItemUseCase] writes to Room, which HomeViewModel's reactive
 * `tasks`-derived selection picks up automatically.
 */
class WarrantyEnricher @Inject constructor(
    private val receiptParser: GeminiReceiptParser,
    private val repository: ReceiptRepository,
    private val updateReceiptItemUseCase: UpdateReceiptItemUseCase
) {
    suspend fun refreshWarranty(task: ReceiptItem) {
        try {
            val detectedBrand = task.brand
            val brandOrMerchant = if (!detectedBrand.isNullOrBlank()) detectedBrand else task.merchantName
            val warranty = receiptParser.findDetailedWarrantyInfo(
                task.itemName,
                brandOrMerchant,
                task.category
            )

            val finalBrand = if (task.brand.isNullOrBlank()) warranty.brand else task.brand
            val finalBrandOrMerchant = if (!finalBrand.isNullOrBlank()) finalBrand else task.merchantName

            val mfrMonths = warranty.warranty_months ?: 0
            val months = if (mfrMonths > 0) mfrMonths else 12
            val mfrExpiry = task.purchaseDate.plusMonths(months.toLong())

            val primaryLayer = CoverageLayer(
                type = CoverageType.MANUFACTURER_LIMITED,
                providerName = warranty.provider_name ?: finalBrandOrMerchant,
                durationMonths = months,
                startDateString = task.purchaseDateString,
                expiryDateString = mfrExpiry.toString(),
                claimPortalUrl = warranty.claim_url,
                supportPhone = warranty.support_phone,
                coversAccidental = false,
                requirements = warranty.requirements.ifEmpty { listOf("Original Receipt", "Serial Number") },
                claimSteps = warranty.claim_steps.ifEmpty { listOf("Contact manufacturer support", "Provide proof of purchase") },
                coveredSummary = warranty.covered_summary ?: "Hardware defects, manufacturing flaws, parts & labor.",
                exclusionsSummary = warranty.exclusions_summary ?: "Accidental drops, liquid damage, misuse."
            )

            val returnLayer = if ((task.returnPolicyDays ?: -1) >= 0 && task.returnDeadlineDateString != null) {
                CoverageLayer(
                    type = CoverageType.RETAILER_RETURN,
                    providerName = task.merchantName,
                    durationMonths = 0,
                    startDateString = task.purchaseDateString,
                    expiryDateString = task.returnDeadlineDateString,
                    claimPortalUrl = null,
                    supportPhone = null,
                    coversAccidental = true,
                    requirements = listOf("Original Receipt", "Original Packaging"),
                    claimSteps = listOf("Bring item and receipt to store", "Request full refund or exchange")
                )
            } else null

            val existingOtherLayers = task.coverageLayers.filter {
                it.type != CoverageType.MANUFACTURER_LIMITED &&
                it.type != CoverageType.RETAILER_RETURN
            }

            // Re-fetch latest task state from the repository to preserve concurrent edits
            // (such as priceTrackingUntil or priceTrackingActive) made while this lookup ran.
            val latestTask = repository.getItemById(task.id.toLongOrNull() ?: -1L) ?: task

            val enhancedTask = latestTask.copy(
                hasWarranty = true,
                brand = finalBrand,
                warrantyMonths = months,
                warrantyType = warranty.warranty_type,
                warrantyProviderName = warranty.provider_name ?: finalBrandOrMerchant,
                claimPortalUrl = warranty.claim_url,
                supportPhone = warranty.support_phone,
                requiredForClaim = warranty.requirements.ifEmpty { listOf("Original Receipt", "Serial Number") },
                claimSteps = warranty.claim_steps.ifEmpty { listOf("Contact manufacturer support", "Provide proof of purchase") },
                whatIsCovered = warranty.covered_summary ?: "Hardware defects, manufacturing flaws, parts & labor.",
                whatIsExcluded = warranty.exclusions_summary ?: "Accidental drops, liquid damage, misuse.",
                warrantyExpiryDateString = mfrExpiry.toString(),
                coverageLayers = listOfNotNull(returnLayer, primaryLayer) + existingOtherLayers
            )

            updateReceiptItemUseCase.execute(enhancedTask)
        } catch (e: Exception) {
            android.util.Log.e("WarrantyEnricher", "Failed to refresh warranty for re-matched item ${task.itemName}", e)
        }
    }
}

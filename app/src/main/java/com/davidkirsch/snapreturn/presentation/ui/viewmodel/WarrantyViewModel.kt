package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.data.repository.CardBenefitRepository
import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.CoverageLayer
import com.davidkirsch.snapreturn.domain.model.CoverageType
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.domain.usecase.UpdateReceiptItemUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * WarrantyViewModel - looks up, applies, and edits warranty/coverage
 * information for a single [ReceiptItem] passed in directly by the caller,
 * rather than looking tasks up from a shared list. Persisted changes flow
 * back to the UI through HomeViewModel's existing reactive `tasks`-derived
 * selection (selectedTaskForWarranty/selectedTaskForView), so this
 * ViewModel doesn't need to own or duplicate the task list itself.
 */
@HiltViewModel
class WarrantyViewModel @Inject constructor(
    private val updateReceiptItemUseCase: UpdateReceiptItemUseCase,
    private val repository: ReceiptRepository,
    private val receiptParser: GeminiReceiptParser,
    val cardBenefitRepository: CardBenefitRepository
) : ViewModel() {

    private val _isSearchingWarranty = MutableStateFlow(false)
    val isSearchingWarranty: StateFlow<Boolean> = _isSearchingWarranty.asStateFlow()

    fun updateSerialNumber(task: ReceiptItem, serialNumber: String) {
        viewModelScope.launch {
            updateReceiptItemUseCase.execute(task.copy(serialNumber = serialNumber))
        }
    }

    /**
     * Sets (or clears) the credit-card-based coverage layers for [task]
     * using real, curated per-network/tier terms instead of a fabricated
     * generic assumption.
     * @param tierKey "NETWORK:TIER" (e.g. "VISA:SIGNATURE"), or null to
     * remove any existing credit-card coverage layers.
     */
    fun toggleCreditCardCoverage(task: ReceiptItem, tierKey: String?) {
        viewModelScope.launch {
            val withoutCardLayers = task.coverageLayers.filter {
                it.type != CoverageType.CREDIT_CARD_EXTENDED &&
                it.type != CoverageType.CREDIT_CARD_PURCHASE_PROTECTION
            }

            // tierKey is a CardBenefitRepository.CardProgramOption.key, e.g.
            // "ISSUER|CHASE|SAPPHIRE" or "NET|VISA|SIGNATURE" (also accepts
            // the legacy "NETWORK:TIER" shape from older app versions).
            val tierBenefits = tierKey?.let { cardBenefitRepository.getBenefitsForKey(it) }

            val newCardLayers = tierBenefits?.let {
                cardBenefitRepository.buildCoverageLayers(
                    it,
                    task.purchaseDate,
                    task.warrantyMonths.takeIf { m -> m > 0 }
                )
            } ?: emptyList()

            updateReceiptItemUseCase.execute(task.copy(coverageLayers = withoutCardLayers + newCardLayers))
        }
    }

    /**
     * Sets (or clears, with null) which currently-overlapping coverage
     * layer the user wants treated as primary for filing a claim -- e.g.
     * choosing to file through a credit card's purchase protection instead
     * of an active store protection plan. See
     * ReceiptItem.determineActiveCoverage() for how this is applied; it's
     * ignored automatically once that layer is no longer actually active.
     */
    fun setPreferredPrimaryCoverage(task: ReceiptItem, type: CoverageType?) {
        viewModelScope.launch {
            updateReceiptItemUseCase.execute(task.copy(preferredPrimaryCoverageType = type?.name))
        }
    }

    fun lookupWarrantyForItem(task: ReceiptItem) {
        viewModelScope.launch {
            _isSearchingWarranty.value = true
            try {
                val warranty = receiptParser.findDetailedWarrantyInfo(
                    task.itemName,
                    task.brand ?: task.merchantName,
                    task.category
                )

                val mfrMonths = warranty.warranty_months ?: 0
                if (mfrMonths > 0) {
                    val latestItem = repository.getItemById(task.id.toLongOrNull() ?: -1L) ?: task
                    val mfrExpiry = latestItem.purchaseDate.plusMonths(mfrMonths.toLong())

                    val primaryLayer = CoverageLayer(
                        type = CoverageType.MANUFACTURER_LIMITED,
                        providerName = warranty.provider_name ?: latestItem.merchantName,
                        durationMonths = mfrMonths,
                        startDateString = latestItem.purchaseDateString,
                        expiryDateString = mfrExpiry.toString(),
                        claimPortalUrl = warranty.claim_url,
                        supportPhone = warranty.support_phone,
                        coversAccidental = false,
                        requirements = warranty.requirements,
                        claimSteps = warranty.claim_steps,
                        coveredSummary = warranty.covered_summary,
                        exclusionsSummary = warranty.exclusions_summary
                    )

                    val updatedTask = latestItem.copy(
                        hasWarranty = true,
                        warrantyMonths = mfrMonths,
                        warrantyProviderName = warranty.provider_name,
                        claimPortalUrl = warranty.claim_url,
                        supportPhone = warranty.support_phone,
                        requiredForClaim = warranty.requirements,
                        claimSteps = warranty.claim_steps,
                        whatIsCovered = warranty.covered_summary,
                        whatIsExcluded = warranty.exclusions_summary,
                        warrantyExpiryDateString = mfrExpiry.toString(),
                        coverageLayers = (latestItem.coverageLayers.filter { it.type != CoverageType.MANUFACTURER_LIMITED }) + primaryLayer
                    )
                    updateReceiptItemUseCase.execute(updatedTask)
                }
            } catch (e: Exception) {
                android.util.Log.e("WarrantyViewModel", "Failed to lookup warranty for ${task.itemName}", e)
            } finally {
                _isSearchingWarranty.value = false
            }
        }
    }
}

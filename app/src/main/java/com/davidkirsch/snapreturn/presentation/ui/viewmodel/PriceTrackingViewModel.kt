package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.presentation.utils.WarrantyEnricher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * PriceTrackingViewModel - handles product search/re-matching for a task's
 * scanned item. Like WarrantyViewModel, it operates on ReceiptItem/ids
 * passed in directly by the caller rather than owning a copy of the task
 * list; persisted changes flow back to the UI through HomeViewModel's
 * existing reactive `tasks`-derived selection.
 */
@HiltViewModel
class PriceTrackingViewModel @Inject constructor(
    private val repository: ReceiptRepository,
    private val warrantyEnricher: WarrantyEnricher
) : ViewModel() {

    suspend fun searchProducts(query: String, merchant: String, brand: String?): List<GeminiReceiptParser.ProductSearchResult> {
        return repository.searchProducts(query, merchant, brand).getOrDefault(emptyList())
    }

    suspend fun correctAndEnrichItem(itemId: Long, productId: String, stockImageUrl: String?, productTitle: String? = null, productBrand: String? = null): Result<ReceiptItem> {
        val result = repository.correctAndEnrichItem(itemId, productId, stockImageUrl, productTitle, productBrand)
        if (result.isSuccess) {
            val updated = result.getOrNull()
            if (updated != null) {
                // Force warranty lookup and refresh for the newly selected product.
                // Fire-and-forget, same as before: the UI reflects it once the
                // warranty lookup finishes persisting via HomeViewModel's reactive
                // task-list-derived selection.
                viewModelScope.launch {
                    warrantyEnricher.refreshWarranty(updated)
                }
            }
        }
        return result
    }
}

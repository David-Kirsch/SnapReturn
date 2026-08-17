package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.domain.usecase.GetUpcomingDeadlinesUseCase
import com.davidkirsch.snapreturn.domain.usecase.MarkItemAsReturnedUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ReceiptsViewModel - Manages receipt list state and operations
 * Provides upcoming deadlines and handles item marking as returned
 */
class ReceiptsViewModel(
    getUpcomingDeadlinesUseCase: GetUpcomingDeadlinesUseCase,
    private val markItemAsReturnedUseCase: MarkItemAsReturnedUseCase
) : ViewModel() {

    // Get upcoming deadlines (next 30 days) and convert to StateFlow
    val upcomingItems: StateFlow<List<ReceiptItem>> = getUpcomingDeadlinesUseCase.execute()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    // Get expired items and convert to StateFlow
    val expiredItems: StateFlow<List<ReceiptItem>> = getUpcomingDeadlinesUseCase.getExpiredItems()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    /**
     * Mark an item as returned
     * @param receiptId ID of the receipt containing the item
     * @param itemId ID of the item to mark as returned
     */
    fun markItemAsReturned(receiptId: Long, itemId: Long) {
        viewModelScope.launch {
            markItemAsReturnedUseCase.execute(receiptId, itemId)
                .onSuccess {
                    // Item marked as returned, list will update automatically via Flow
                }
                .onFailure { error ->
                    // Handle error (could emit to a separate error channel)
                    error.printStackTrace()
                }
        }
    }
}

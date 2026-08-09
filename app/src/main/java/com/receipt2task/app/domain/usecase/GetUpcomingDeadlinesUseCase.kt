package com.receipt2task.app.domain.usecase

import com.receipt2task.app.data.repository.ReceiptRepository
import com.receipt2task.app.domain.model.ReceiptItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/**
 * GetUpcomingDeadlinesUseCase - Retrieves receipts with return deadlines
 * within the next N days, sorted by urgency
 */
class GetUpcomingDeadlinesUseCase(
    private val repository: ReceiptRepository
) {
    /**
     * Get items due within the next [daysFromNow] days
     * @param daysFromNow Number of days to look ahead (default: 30 days)
     * @return Flow of items sorted by deadline (urgent first)
     */
    fun execute(daysFromNow: Int = 30): Flow<List<ReceiptItem>> {
        val targetDate = LocalDate.now().plusDays(daysFromNow.toLong())
        val targetMillis = targetDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        
        return repository.getUpcomingItems(targetMillis).map { items ->
            // Sort by deadline: overdue first, then by days remaining
            items.sortedBy { item ->
                item.returnDeadlineDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
    }

    /**
     * Get items that are overdue for return
     * @return Flow of expired items sorted by deadline (oldest first)
     */
    fun getExpiredItems(): Flow<List<ReceiptItem>> {
        return repository.getExpiredItems().map { items ->
            items.sortedBy { item ->
                item.returnDeadlineDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
    }
}

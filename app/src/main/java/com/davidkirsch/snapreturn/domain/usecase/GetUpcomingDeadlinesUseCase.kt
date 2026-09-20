package com.davidkirsch.snapreturn.domain.usecase

import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * GetUpcomingDeadlinesUseCase - Retrieves receipts with return deadlines
 * within the next N days, sorted by urgency
 */
class GetUpcomingDeadlinesUseCase @Inject constructor(
    private val repository: ReceiptRepository
) {
    /**
     * Get items due within the next [daysFromNow] days
     * @param daysFromNow Number of days to look ahead (default: 30 days)
     * @return Flow of items sorted by deadline (urgent first)
     */
    fun execute(
        currentDate: LocalDate = LocalDate.now(),
        daysFromNow: Int = 30,
        includeExpired: Boolean = false,
        includeReturned: Boolean = false
    ): Flow<List<ReceiptItem>> {
        if (includeReturned) {
            return repository.getAllItems().map { items ->
                items.sortedWith(compareBy(nullsLast()) { it.returnDeadlineDate })
            }
        }
        if (includeExpired) {
            return repository.getAllUnreturnedItems().map { items ->
                items.sortedWith(compareBy(nullsLast()) { it.returnDeadlineDate })
            }
        }

        // Use start of today (midnight) for date comparison
        val todayStartMs = currentDate
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val targetDate = currentDate.plusDays(daysFromNow.toLong())
        val targetMillis = targetDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        
        android.util.Log.d("GetUpcomingDeadlines", "Fetching items from $currentDate to $targetDate")
        android.util.Log.d("GetUpcomingDeadlines", "Start ms: $todayStartMs, Target ms: $targetMillis")
        
        return repository.getUpcomingItems(todayStartMs).map { items ->
            android.util.Log.d("GetUpcomingDeadlines", "DAO returned ${items.size} items")
            
            // Filter by deadline: only items due within the window
            val filtered = items.filter { item ->
                val deadline = item.returnDeadlineDate ?: return@filter false
                val deadlineMs = deadline.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                deadlineMs <= targetMillis
            }.sortedWith(compareBy(nullsLast()) { it.returnDeadlineDate })
            
            android.util.Log.d("GetUpcomingDeadlines", "After filtering: ${filtered.size} items within window")
            filtered
        }
    }

    /**
     * Get items that are overdue for return
     * @return Flow of expired items sorted by deadline (oldest first)
     */
    fun getExpiredItems(): Flow<List<ReceiptItem>> {
        return repository.getExpiredItems().map { items ->
            items.sortedBy { item ->
                item.returnDeadlineDate?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE
            }
        }
    }
}

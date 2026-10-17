package com.davidkirsch.snapreturn.presentation.ui.screens

import com.davidkirsch.snapreturn.domain.model.PriceDropSavingsEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class DedupePriceDropEventsTest {

    private fun event(itemId: Long, saved: Double, detectedAt: Long) = PriceDropSavingsEvent(
        itemId = itemId,
        itemName = "Item $itemId",
        merchantName = "Store",
        category = "Other",
        originalPrice = 100.0,
        newPrice = 100.0 - saved,
        amountSaved = saved,
        currency = "USD",
        detectedAt = detectedAt
    )

    @Test
    fun `successive drops on one item count only the deepest`() {
        val events = listOf(event(1, 19.01, 1_000), event(1, 50.00, 2_000))

        val result = dedupePriceDropEvents(events, liveItemIds = setOf(1))

        assertEquals(1, result.size)
        assertEquals(50.00, result.sumOf { it.amountSaved }, 0.001)
    }

    @Test
    fun `a later smaller drop does not replace an earlier deeper one`() {
        val events = listOf(event(1, 50.00, 1_000), event(1, 19.01, 2_000))

        val result = dedupePriceDropEvents(events, liveItemIds = setOf(1))

        assertEquals(listOf(1_000L), result.map { it.detectedAt })
    }

    @Test
    fun `different items are each counted`() {
        val events = listOf(event(1, 19.01, 1_000), event(1, 50.00, 2_000), event(2, 10.00, 1_500))

        val result = dedupePriceDropEvents(events, liveItemIds = setOf(1, 2))

        assertEquals(60.00, result.sumOf { it.amountSaved }, 0.001)
    }

    @Test
    fun `events for deleted items are dropped`() {
        val events = listOf(event(1, 50.00, 1_000), event(2, 10.00, 1_500))

        val result = dedupePriceDropEvents(events, liveItemIds = setOf(2))

        assertEquals(listOf(2L), result.map { it.itemId })
    }
}

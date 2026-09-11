package com.davidkirsch.snapreturn.presentation.ui.utils

import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyFormatterTest {

    @Test
    fun `format PHP currency uses peso symbol`() {
        val result = CurrencyFormatter.format(3414.0, "PHP")
        assertTrue("Expected $result to contain ₱", result.contains("₱"))
        assertTrue("Expected $result to contain 3,414.00", result.contains("3,414.00"))
    }

    @Test
    fun `format USD currency uses dollar symbol`() {
        val result = CurrencyFormatter.format(3414.0, "USD")
        assertTrue("Expected $result to contain $", result.contains("$"))
        assertTrue("Expected $result to contain 3,414.00", result.contains("3,414.00"))
    }

    @Test
    fun `getCurrencySymbol returns correct symbols`() {
        assertEquals("₱", CurrencyFormatter.getCurrencySymbol("PHP"))
        assertEquals("$", CurrencyFormatter.getCurrencySymbol("USD"))
        assertEquals("€", CurrencyFormatter.getCurrencySymbol("EUR"))
        assertEquals("£", CurrencyFormatter.getCurrencySymbol("GBP"))
    }
}

package com.davidkirsch.snapreturn.presentation.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class BillingUtilsTest {

    @Test
    fun parseIso8601Duration_days() {
        assertEquals("1 day", BillingUtils.parseIso8601Duration("P1D"))
        assertEquals("3 days", BillingUtils.parseIso8601Duration("P3D"))
        assertEquals("1 week", BillingUtils.parseIso8601Duration("P7D"))
        assertEquals("2 weeks", BillingUtils.parseIso8601Duration("P14D"))
    }

    @Test
    fun parseIso8601Duration_weeks() {
        assertEquals("1 week", BillingUtils.parseIso8601Duration("P1W"))
        assertEquals("2 weeks", BillingUtils.parseIso8601Duration("P2W"))
    }

    @Test
    fun parseIso8601Duration_months() {
        assertEquals("1 month", BillingUtils.parseIso8601Duration("P1M"))
        assertEquals("3 months", BillingUtils.parseIso8601Duration("P3M"))
    }

    @Test
    fun parseIso8601Duration_years() {
        assertEquals("1 year", BillingUtils.parseIso8601Duration("P1Y"))
    }

    @Test
    fun parseIso8601Duration_invalid() {
        assertEquals("invalid", BillingUtils.parseIso8601Duration("invalid"))
        assertEquals("", BillingUtils.parseIso8601Duration(""))
    }
}

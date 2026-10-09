package com.davidkirsch.snapreturn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SubscriptionTierTest {

    @Test
    fun `retired Premium tier is read as Pro`() {
        assertEquals(SubscriptionTier.PRO, SubscriptionTier.fromName("PREMIUM"))
        assertEquals(SubscriptionTier.PRO, SubscriptionTier.fromName("premium"))
    }

    @Test
    fun `current tiers round-trip`() {
        SubscriptionTier.entries.forEach { assertEquals(it, SubscriptionTier.fromName(it.name)) }
    }

    @Test
    fun `missing or unknown values fall back to Free`() {
        assertEquals(SubscriptionTier.FREE, SubscriptionTier.fromName(null))
        assertEquals(SubscriptionTier.FREE, SubscriptionTier.fromName(""))
        assertEquals(SubscriptionTier.FREE, SubscriptionTier.fromName("GOLD"))
    }
}

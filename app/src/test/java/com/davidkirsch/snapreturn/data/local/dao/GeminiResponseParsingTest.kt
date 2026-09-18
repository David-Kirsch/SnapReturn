package com.davidkirsch.snapreturn.data.local.dao

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiResponseParsingTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun testParseReturnPolicyVerified() {
        val rawJson = """
            {
              "return_days": 30,
              "confidence": "high",
              "notes": "Standard return window",
              "domain": "target.com",
              "source_url": "https://www.target.com/returns",
              "statutory_rights_summary": "14-day statutory cooling off period in EU",
              "verified": true,
              "policy_source": "lookup",
              "fetched_at": 1726488000000,
              "from_cache": false
            }
        """.trimIndent()

        val result = json.decodeFromString<GeminiReceiptParser.PolicyResult>(rawJson)

        assertEquals(30, result.returnDays)
        assertEquals("high", result.confidence)
        assertEquals("Standard return window", result.notes)
        assertEquals("target.com", result.domain)
        assertEquals("https://www.target.com/returns", result.sourceUrl)
        assertEquals("14-day statutory cooling off period in EU", result.statutoryRightsSummary)
        assertTrue(result.verified)
        assertEquals("lookup", result.policySource)
        assertEquals(1726488000000L, result.fetchedAt)
        assertFalse(result.fromCache)
    }

    @Test
    fun testParseReturnPolicyUnverifiedNullDays() {
        val rawJson = """
            {
              "return_days": null,
              "confidence": "none",
              "verified": false,
              "policy_source": "lookup"
            }
        """.trimIndent()

        val result = json.decodeFromString<GeminiReceiptParser.PolicyResult>(rawJson)

        assertNull(result.returnDays)
        assertEquals("none", result.confidence)
        assertNull(result.sourceUrl)
        assertNull(result.statutoryRightsSummary)
        assertFalse(result.verified)
        assertEquals("lookup", result.policySource)
    }

    @Test
    fun testParseDetailedWarrantyVerified() {
        val rawJson = """
            {
              "warranty_months": 24,
              "warranty_type": "MANUFACTURER",
              "brand": "Sony",
              "provider_name": "Sony Electronics",
              "claim_url": "https://www.sony.com/support",
              "support_phone": "1-800-222-7669",
              "requirements": ["Receipt", "Serial Number"],
              "claim_steps": ["Call support", "Ship device"],
              "covered_summary": "Hardware defects and electrical failures",
              "exclusions_summary": "Liquid damage and drops",
              "statutory_rights_summary": "2-year statutory guarantee under EU law",
              "confidence": "high",
              "verified": true,
              "source_url": "https://www.sony.com/warranty-info"
            }
        """.trimIndent()

        val result = json.decodeFromString<GeminiReceiptParser.DetailedWarrantyResult>(rawJson)

        assertEquals(24, result.warranty_months)
        assertEquals("MANUFACTURER", result.warranty_type)
        assertEquals("Sony", result.brand)
        assertEquals("Sony Electronics", result.provider_name)
        assertEquals("https://www.sony.com/support", result.claim_url)
        assertEquals("1-800-222-7669", result.support_phone)
        assertEquals(2, result.requirements.size)
        assertEquals(2, result.claim_steps.size)
        assertEquals("2-year statutory guarantee under EU law", result.statutory_rights_summary)
        assertTrue(result.verified)
        assertEquals("https://www.sony.com/warranty-info", result.source_url)
    }

    @Test
    fun testParseDetailedWarrantyUnverifiedNullPhoneAndClaimUrl() {
        val rawJson = """
            {
              "warranty_months": null,
              "warranty_type": null,
              "claim_url": null,
              "support_phone": null,
              "confidence": "low",
              "verified": false
            }
        """.trimIndent()

        val result = json.decodeFromString<GeminiReceiptParser.DetailedWarrantyResult>(rawJson)

        assertNull(result.warranty_months)
        assertNull(result.warranty_type)
        assertNull(result.claim_url)
        assertNull(result.support_phone)
        assertEquals("low", result.confidence)
        assertFalse(result.verified)
        assertTrue(result.requirements.isEmpty())
        assertTrue(result.claim_steps.isEmpty())
    }

    @Test
    fun testParseMerchantDomain() {
        val rawJson = """
            {
              "domain": "walmart.com",
              "source_url": "https://www.walmart.com",
              "fetched_at": 1726488000000,
              "from_cache": true
            }
        """.trimIndent()

        val result = json.decodeFromString<GeminiReceiptParser.MerchantDomainResult>(rawJson)

        assertEquals("walmart.com", result.domain)
        assertEquals("https://www.walmart.com", result.sourceUrl)
        assertEquals(1726488000000L, result.fetchedAt)
        assertTrue(result.fromCache)
    }
}

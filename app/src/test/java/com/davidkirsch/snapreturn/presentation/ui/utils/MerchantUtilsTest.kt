package com.davidkirsch.snapreturn.presentation.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MerchantUtilsTest {

    @Test
    fun `getMerchantDomain resolves common retailers correctly`() {
        assertEquals("target.com", MerchantUtils.getMerchantDomain("Target"))
        assertEquals("target.com", MerchantUtils.getMerchantDomain("Target Store #1234"))
        assertEquals("bestbuy.com", MerchantUtils.getMerchantDomain("Best Buy"))
        assertEquals("bestbuy.com", MerchantUtils.getMerchantDomain("BestBuy Electronics"))
        assertEquals("walmart.com", MerchantUtils.getMerchantDomain("Walmart Supercenter"))
        assertEquals("amazon.com", MerchantUtils.getMerchantDomain("Amazon.com"))
        assertEquals("apple.com", MerchantUtils.getMerchantDomain("Apple Store"))
        assertEquals("nike.com", MerchantUtils.getMerchantDomain("Nike Factory Outlet"))
        assertEquals("nordstrom.com", MerchantUtils.getMerchantDomain("Nordstrom"))
    }

    @Test
    fun `getMerchantDomain handles explicit domains and URLs`() {
        assertEquals("example.com", MerchantUtils.getMerchantDomain("example.com"))
        assertEquals("shop.com", MerchantUtils.getMerchantDomain("https://shop.com/store"))
    }

    @Test
    fun `getMerchantDomain returns null for unknown merchant without domain format`() {
        assertNull(MerchantUtils.getMerchantDomain("Unknown Local Shop"))
        assertNull(MerchantUtils.getMerchantDomain(null))
        assertNull(MerchantUtils.getMerchantDomain(""))
    }
}

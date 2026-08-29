package com.davidkirsch.snapreturn.presentation.ui.utils

import android.content.Context
import com.davidkirsch.snapreturn.R

object MerchantUtils {
    /**
     * Map of common retailer keywords to their specific logo resource names.
     * This allows "Apple Store" to match "apple_store_logo", etc.
     */
    private val commonMerchantMap = mapOf(
        "apple" to "apple_store_logo",
        "walmart" to "walmart_logo",
        "amazon" to "amazon_logo",
        "target" to "target_logo",
        "best buy" to "best_buy_logo",
        "home depot" to "home_depot_logo",
        "lowe" to "lowes_logo",
        "costco" to "costco_logo",
        "cvs" to "cvs_logo",
        "nike" to "nike_logo",
        "whole foods" to "whole_foods_logo",
        "amazon" to "amazon_logo",
        "wal-mart" to "walmart_logo",
    )

    /**
     * Returns the drawable resource ID for a merchant's logo based on their name.
     * Returns null if no specific logo is found.
     */
    fun getMerchantLogo(context: Context, merchantName: String?): Int? {
        if (merchantName == null) return null
        val lowerName = merchantName.lowercase()

        // 1. High-priority check for common retailers using 'contains'
        for ((keyword, resourceName) in commonMerchantMap) {
            if (lowerName.contains(keyword)) {
                val resId = context.resources.getIdentifier(resourceName, "drawable", context.packageName)
                if (resId != 0) return resId
            }
        }
        
        // 2. Dynamic Fallback: Normalize and look for exact resource match
        val normalizedName = lowerName
            .replace("'", "")
            .replace(" ", "_")
            .replace("-", "")
            .replace("&", "and")
        
        val resourceName = "${normalizedName}_logo"
        var resId = context.resources.getIdentifier(resourceName, "drawable", context.packageName)
        
        // 3. Last-ditch: Try removing underscores (e.g. wal_mart -> walmart)
        if (resId == 0 && normalizedName.contains("_")) {
            val tightName = normalizedName.replace("_", "")
            resId = context.resources.getIdentifier("${tightName}_logo", "drawable", context.packageName)
        }
        
        return if (resId != 0) resId else null
    }
}

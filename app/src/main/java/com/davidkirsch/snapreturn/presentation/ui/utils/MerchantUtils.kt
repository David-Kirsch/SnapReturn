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
     * Map of common retailer names/keywords to their clean official web domain.
     * Maps merchant/retailer name -> domain (e.g., "Target" -> "target.com").
     */
    private val merchantDomainMap = mapOf(
        "target" to "target.com",
        "best buy" to "bestbuy.com",
        "bestbuy" to "bestbuy.com",
        "walmart" to "walmart.com",
        "wal-mart" to "walmart.com",
        "amazon" to "amazon.com",
        "apple" to "apple.com",
        "apple store" to "apple.com",
        "home depot" to "homedepot.com",
        "homedepot" to "homedepot.com",
        "lowes" to "lowes.com",
        "lowe's" to "lowes.com",
        "costco" to "costco.com",
        "cvs" to "cvs.com",
        "walgreens" to "walgreens.com",
        "nike" to "nike.com",
        "whole foods" to "wholefoodsmarket.com",
        "trader joe" to "traderjoes.com",
        "nordstrom" to "nordstrom.com",
        "macy" to "macys.com",
        "kohl" to "kohls.com",
        "gap" to "gap.com",
        "old navy" to "oldnavy.com",
        "athleta" to "athleta.com",
        "banana republic" to "bananarepublic.com",
        "lululemon" to "lululemon.com",
        "sephora" to "sephora.com",
        "ulta" to "ulta.com",
        "ikea" to "ikea.com",
        "rei" to "rei.com",
        "wayfair" to "wayfair.com",
        "staples" to "staples.com",
        "office depot" to "officedepot.com",
        "officemax" to "officedepot.com",
        "micro center" to "microcenter.com",
        "microcenter" to "microcenter.com",
        "dick" to "dickssportinggoods.com",
        "bed bath" to "bedbathandbeyond.com",
        "petco" to "petco.com",
        "petsmart" to "petsmart.com",
        "chewy" to "chewy.com",
        "sam's club" to "samsclub.com",
        "sams club" to "samsclub.com",
        "tj maxx" to "tjmaxx.tjx.com",
        "tjmaxx" to "tjmaxx.tjx.com",
        "t.j. maxx" to "tjmaxx.tjx.com",
        "marshalls" to "marshalls.com",
        "ross" to "rossstores.com",
        "bj's" to "bjs.com",
        "bjs" to "bjs.com",
        "kroger" to "kroger.com",
        "safeway" to "safeway.com",
        "albertsons" to "albertsons.com",
        "publix" to "publix.com",
        "h-e-b" to "heb.com",
        "heb" to "heb.com",
        "meijer" to "meijer.com",
        "aldi" to "aldi.us",
        "dsw" to "dsw.com",
        "zappos" to "zappos.com",
        "gamestop" to "gamestop.com",
        "game stop" to "gamestop.com",
        "foot locker" to "footlocker.com",
        "footlocker" to "footlocker.com",
        "uniqlo" to "uniqlo.com",
        "h&m" to "hm.com",
        "h & m" to "hm.com",
        "zara" to "zara.com",
        "autozone" to "autozone.com",
        "advance auto" to "advanceautoparts.com",
        "o'reilly" to "oreillyauto.com",
        "oreilly" to "oreillyauto.com",
        "dollar general" to "dollargeneral.com",
        "dollar tree" to "dollartree.com",
        "five below" to "fivebelow.com"
    )

    /**
     * Returns the official website domain for a given merchant name.
     * Returns null if no matching domain is found.
     */
    fun getMerchantDomain(merchantName: String?): String? {
        if (merchantName.isNullOrBlank()) return null
        val lowerName = merchantName.trim().lowercase()

        // 1. Check if merchantName is already a domain (e.g. "target.com" or "https://bestbuy.com")
        val cleanDomain = lowerName
            .removePrefix("http://")
            .removePrefix("https://")
            .removePrefix("www.")
            .split("/").firstOrNull()
        if (cleanDomain != null && cleanDomain.contains(".") && !cleanDomain.contains(" ")) {
            return cleanDomain
        }

        // 2. High-priority keyword check
        for ((keyword, domain) in merchantDomainMap) {
            if (lowerName.contains(keyword)) {
                return domain
            }
        }

        return null
    }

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

package com.davidkirsch.snapreturn.presentation.ui.utils

import android.content.Context
import com.davidkirsch.snapreturn.R

object MerchantUtils {
    /**
     * Returns the drawable resource ID for a merchant's logo based on their name.
     * Returns null if no specific logo is found.
     */
    fun getMerchantLogo(context: Context, merchantName: String?): Int? {
        if (merchantName == null) return null
        
        val normalizedName = merchantName.lowercase()
            .replace("'", "")
            .replace(" ", "_")
            .replace("-", "")
            .replace("&", "and")
        
        val resourceName = "${normalizedName}_logo"
        val resId = context.resources.getIdentifier(resourceName, "drawable", context.packageName)
        
        return if (resId != 0) resId else null
    }
}

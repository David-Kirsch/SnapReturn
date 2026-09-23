package com.davidkirsch.snapreturn.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Data model for remote application configuration fetched from Firebase Storage.
 */
@JsonClass(generateAdapter = true)
data class AppConfig(
    @field:Json(name = "max_active_items_subscribed") val maxActiveItemsSubscribed: Int? = null,
    @field:Json(name = "max_active_items_free") val maxActiveItemsFree: Int? = null,
    @field:Json(name = "max_active_items") val maxActiveItems: Int? = null,
    // Kill switch for the support chat feature (Settings screen chat bubble). Absent or
    // false = hidden. Lets it be turned on/off for everyone without an app release.
    @field:Json(name = "support_chat_enabled") val supportChatEnabled: Boolean? = null
) {
    /**
     * Helper to get active item limit based on subscription tier.
     */
    fun getMaxActiveItems(isSubscribed: Boolean = true): Int {
        return if (isSubscribed) {
            maxActiveItemsSubscribed ?: maxActiveItems ?: DEFAULT_MAX_ACTIVE_ITEMS_SUBSCRIBED
        } else {
            maxActiveItemsFree ?: DEFAULT_MAX_ACTIVE_ITEMS_FREE
        }
    }

    companion object {
        const val DEFAULT_MAX_ACTIVE_ITEMS_SUBSCRIBED = 10
        const val DEFAULT_MAX_ACTIVE_ITEMS_FREE = 1
    }
}

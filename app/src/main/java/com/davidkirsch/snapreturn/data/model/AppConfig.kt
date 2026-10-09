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
    // Kill switch for the AI assistant chat (Settings screen chat bubble and Help & FAQ
    // button). Absent = on; set false to hide it for everyone without an app release.
    @field:Json(name = "assistant_chat_enabled") val assistantChatEnabled: Boolean? = null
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
        // Used until config/app_config.json has been fetched once.
        const val DEFAULT_MAX_ACTIVE_ITEMS_SUBSCRIBED = 50
        const val DEFAULT_MAX_ACTIVE_ITEMS_FREE = 10
    }
}

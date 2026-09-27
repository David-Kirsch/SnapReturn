package com.davidkirsch.snapreturn.domain.model

/**
 * Represents a single product listing for wishlist items.
 */
data class WishlistPriceListing(
    val price: Double = 0.0,
    val retailer: String = "",
    val title: String = "",
    val url: String = "",
    val base_price: Double = 0.0
)

/**
 * Domain model representing an item in the user's wishlist.
 */
data class WishlistItem(
    val id: String = "",
    val itemName: String = "",
    val brand: String = "",
    val imageUrl: String = "",
    val topPrices: List<WishlistPriceListing> = emptyList(),
    // The user picks a single retailer ("google" or "amazon") to search
    // when adding a wishlist item, and it's fixed for the item's
    // lifetime (like a receipt's merchantName decides ReceiptItem's own
    // single-source productId) -- so productId is unambiguous by
    // construction, the same way. Resetting a match (see
    // WishlistRepository.resetWishlistItemMatch) clears productId but
    // keeps source, so the next background check keeps searching the
    // same retailer rather than guessing.
    val productId: String? = null,
    val source: String = "google",
    val blacklistedProductIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    // How many daily checks in a row have found no valid listing for this
    // item. The backend (processUserWishlistPrices) stops checking once
    // this hits MAX_CONSECUTIVE_WISHLIST_FAILURES (3) and clears topPrices/
    // productId at that point, rather than leaving a stale price in place
    // with no way to tell it's no longer being refreshed. The UI uses this
    // to show a "couldn't find it anymore, search again" state instead of
    // the normal "pricing coming soon" one (see WishlistDetailSheet).
    // Resetting a match (WishlistRepository.resetWishlistItemMatch) resets
    // this back to 0 so the item resumes daily checks.
    val consecutiveFailedChecks: Int = 0
)

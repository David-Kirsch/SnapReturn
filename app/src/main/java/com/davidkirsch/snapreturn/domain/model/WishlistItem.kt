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
    val createdAt: Long = System.currentTimeMillis()
)

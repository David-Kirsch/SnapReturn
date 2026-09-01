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
    val productId: String? = null,
    val blacklistedProductIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

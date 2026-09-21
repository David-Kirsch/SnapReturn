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
    // Wishlist items search both Google Shopping and Amazon (there's no
    // purchase merchant to anchor a single-source search to, unlike a
    // receipt item -- see ReceiptItem's own productId field), so either
    // or both of these may resolve independently. Kept as two fields
    // rather than one shared productId so a Google product_id and an
    // Amazon ASIN can never be confused for each other server-side.
    val googleProductId: String? = null,
    val amazonAsin: String? = null,
    val blacklistedProductIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

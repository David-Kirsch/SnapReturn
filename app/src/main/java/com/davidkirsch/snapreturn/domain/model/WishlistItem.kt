package com.davidkirsch.snapreturn.domain.model

/**
 * Domain model representing an item in the user's wishlist.
 */
data class WishlistItem(
    val id: String = "",
    val itemName: String = "",
    val brand: String = "",
    val imageUrl: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

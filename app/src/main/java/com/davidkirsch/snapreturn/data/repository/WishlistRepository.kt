package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.WishlistItem
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for Wishlist operations in Firestore.
 */
interface WishlistRepository {
    /**
     * Continuous stream of wishlist items for the current user.
     * Path: users/{userId}/wishlist
     */
    fun getWishlistFlow(): Flow<List<WishlistItem>>

    /**
     * Adds a new item to the user's wishlist.
     */
    suspend fun addWishlistItem(name: String, brand: String)

    /**
     * Deletes an item from the user's wishlist.
     */
    suspend fun deleteWishlistItem(itemId: String)

    /**
     * Resets product match for a wishlist item by setting productId to null
     * and appending currentProductId to blacklistedProductIds array in Firestore.
     */
    suspend fun resetWishlistItemMatch(itemId: String, currentProductId: String?)
}

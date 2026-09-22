package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.WishlistItem
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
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
     * Search products for wishlist item selection (Phase 1 search),
     * restricted to a single retailer the user picked in the add-item UI.
     * @param source "google" or "amazon".
     */
    suspend fun searchProducts(query: String, brand: String?, source: String): Result<List<GeminiReceiptParser.ProductSearchResult>>

    /**
     * Adds a new item with a selected product ID, image URL, and source
     * ("google" or "amazon", from ProductSearchResult.source, which
     * always matches the source searchProducts was called with) to the
     * user's wishlist.
     */
    suspend fun addWishlistItemWithProduct(name: String, brand: String, productId: String, source: String, imageUrl: String)

    /**
     * Adds a new item to the user's wishlist.
     */
    suspend fun addWishlistItem(name: String, brand: String)

    /**
     * Deletes an item from the user's wishlist.
     */
    suspend fun deleteWishlistItem(itemId: String)

    /**
     * Resets product match for a wishlist item by clearing productId
     * (keeping its fixed source) and appending the previous productId,
     * if any, to the blacklistedProductIds array in Firestore.
     */
    suspend fun resetWishlistItemMatch(itemId: String, currentProductId: String?)
}

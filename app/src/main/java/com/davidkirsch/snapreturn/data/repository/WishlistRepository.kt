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
     * Search products for wishlist item selection (Phase 1 search).
     */
    suspend fun searchProducts(query: String, brand: String?): Result<List<GeminiReceiptParser.ProductSearchResult>>

    /**
     * Adds a new item with a selected product ID, image URL, and source
     * ("google" or "amazon", from ProductSearchResult.source) to the
     * user's wishlist -- the source decides whether productId is written
     * as googleProductId or amazonAsin.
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
     * Resets product match for a wishlist item by clearing googleProductId
     * and amazonAsin, and appending whichever were set to
     * blacklistedProductIds array in Firestore.
     */
    suspend fun resetWishlistItemMatch(itemId: String, currentGoogleProductId: String?, currentAmazonAsin: String?)
}

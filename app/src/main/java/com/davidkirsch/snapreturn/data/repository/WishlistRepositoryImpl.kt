package com.davidkirsch.snapreturn.data.repository

import android.util.Log
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.domain.model.WishlistItem
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WishlistRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val geminiParser: GeminiReceiptParser
) : WishlistRepository {

    private val userId: String?
        get() = auth.currentUser?.uid

    private fun getWishlistCollection() = userId?.let {
        firestore.collection("users").document(it).collection("wishlist")
    }

    override fun getWishlistFlow(): Flow<List<WishlistItem>> = callbackFlow {
        val collection = getWishlistCollection()
        val registration = if (collection != null) {
            collection
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.e("WishlistRepo", "Listen failed.", error)
                        return@addSnapshotListener
                    }

                    if (snapshot != null) {
                        val items = snapshot.documents.mapNotNull { doc ->
                            doc.toObject(WishlistItem::class.java)?.copy(id = doc.id)
                        }
                        trySend(items)
                    }
                }
        } else {
            trySend(emptyList())
            null
        }

        awaitClose {
            registration?.remove()
        }
    }

    override suspend fun searchProducts(query: String, brand: String?): Result<List<GeminiReceiptParser.ProductSearchResult>> = withContext(Dispatchers.IO) {
        try {
            val results = geminiParser.searchProducts(query, "", brand)
            Result.success(results)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun addWishlistItemWithProduct(name: String, brand: String, productId: String, source: String, imageUrl: String) {
        val collection = getWishlistCollection()
            ?: throw IllegalStateException("User not authenticated")

        val isAmazon = source.equals("amazon", ignoreCase = true)
        val item = WishlistItem(
            itemName = name,
            brand = brand,
            imageUrl = imageUrl,
            googleProductId = if (isAmazon) null else productId,
            amazonAsin = if (isAmazon) productId else null,
            createdAt = System.currentTimeMillis()
        )

        collection.add(item).await()
    }

    override suspend fun addWishlistItem(name: String, brand: String) {
        val collection = getWishlistCollection()
            ?: throw IllegalStateException("User not authenticated")

        val item = WishlistItem(
            itemName = name,
            brand = brand,
            imageUrl = "",
            createdAt = System.currentTimeMillis()
        )

        collection.add(item).await()
    }

    override suspend fun deleteWishlistItem(itemId: String) {
        val collection = getWishlistCollection()
            ?: throw IllegalStateException("User not authenticated")

        collection.document(itemId).delete().await()
    }

    override suspend fun resetWishlistItemMatch(itemId: String, currentGoogleProductId: String?, currentAmazonAsin: String?) {
        val collection = getWishlistCollection()
            ?: throw IllegalStateException("User not authenticated")

        val docRef = collection.document(itemId)
        val updates = mutableMapOf<String, Any?>(
            "googleProductId" to null,
            "amazonAsin" to null,
            "topPrices" to emptyList<com.davidkirsch.snapreturn.domain.model.WishlistPriceListing>()
        )
        val idsToBlacklist = listOfNotNull(
            currentGoogleProductId?.takeIf { it.isNotBlank() },
            currentAmazonAsin?.takeIf { it.isNotBlank() }
        )
        if (idsToBlacklist.isNotEmpty()) {
            updates["blacklistedProductIds"] = FieldValue.arrayUnion(*idsToBlacklist.toTypedArray())
        }
        docRef.update(updates).await()
    }
}

package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.Receipt
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of [FirestoreRepository] using Cloud Firestore.
 */
@Singleton
class FirestoreRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : FirestoreRepository {

    private val userId: String?
        get() = auth.currentUser?.uid

    private fun getReceiptsCollection() = userId?.let {
        firestore.collection("users").document(it).collection("receipts")
    }

    override suspend fun saveReceipt(receipt: Receipt) {
        val collection = getReceiptsCollection() 
            ?: throw IllegalStateException("User not authenticated")
        
        if (receipt.id.isNotEmpty()) {
            collection.document(receipt.id).set(receipt).await()
        } else {
            collection.add(receipt).await()
        }
    }

    override suspend fun getReceipts(): List<Receipt> {
        val uid = userId ?: return emptyList()
        return getReceiptsForUser(uid)
    }

    override suspend fun getReceiptsForUser(userId: String): List<Receipt> {
        val snapshot = firestore.collection("users").document(userId).collection("receipts").get().await()
        return snapshot.toObjects(Receipt::class.java)
    }

    override fun getReceiptsFlow(): Flow<List<Receipt>> = callbackFlow {
        val collection = getReceiptsCollection()
        if (collection == null) {
            trySend(emptyList<Receipt>())
            return@callbackFlow
        }

        // REAL-TIME SNAPSHOT LISTENER
        val registration = collection.addSnapshotListener { snapshot, error ->
            if (error != null) {
                android.util.Log.e("FirestoreRepo", "Listen failed.", error)
                return@addSnapshotListener
            }

            if (snapshot != null) {
                val receipts = snapshot.toObjects(Receipt::class.java)
                trySend(receipts)
            }
        }

        // CRITICAL: This removes the listener when the Flow collector is cancelled
        // (e.g., when the ViewModel's scope is cleared or the Composable leaves the tree)
        awaitClose {
            android.util.Log.d("FirestoreRepo", "Closing real-time listener")
            registration.remove()
        }
    }

    override suspend fun deleteReceipt(receiptId: String) {
        val collection = getReceiptsCollection() 
            ?: throw IllegalStateException("User not authenticated")
        
        collection.document(receiptId).delete().await()
    }

    override suspend fun deleteAllUserReceipts() {
        val collection = getReceiptsCollection() ?: return
        val snapshot = collection.get().await()
        val batch = firestore.batch()
        for (doc in snapshot.documents) {
            batch.delete(doc.reference)
        }
        batch.commit().await()
    }
}

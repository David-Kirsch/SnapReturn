package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.SupportMessage
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of [SupportChatRepository] using Firebase Firestore.
 */
@Singleton
class SupportChatRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : SupportChatRepository {

    private val userId: String?
        get() = auth.currentUser?.uid

    private fun getMessagesCollection() = userId?.let {
        firestore.collection("users").document(it).collection("supportMessages")
    }

    override fun getMessagesFlow(): Flow<List<SupportMessage>> = callbackFlow {
        val collection = getMessagesCollection()
        val registration = if (collection != null) {
            collection
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        android.util.Log.e("SupportChatRepo", "Listen failed.", error)
                        return@addSnapshotListener
                    }

                    if (snapshot != null) {
                        val messages = snapshot.documents.mapNotNull { doc ->
                            try {
                                SupportMessage(
                                    id = doc.id,
                                    sender = doc.getString("sender") ?: SupportMessage.SENDER_USER,
                                    text = doc.getString("text") ?: "",
                                    createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                                )
                            } catch (e: Exception) {
                                android.util.Log.e("SupportChatRepo", "Failed to parse message ${doc.id}", e)
                                null
                            }
                        }
                        trySend(messages)
                    }
                }
        } else {
            trySend(emptyList())
            null
        }

        // CRITICAL: This removes the listener when the Flow collector is cancelled
        // (e.g., when the ViewModel's scope is cleared or the Composable leaves the tree)
        awaitClose {
            android.util.Log.d("SupportChatRepo", "Closing real-time listener")
            registration?.remove()
        }
    }

    override suspend fun sendMessage(text: String): Result<Unit> {
        val collection = getMessagesCollection()
            ?: return Result.failure(IllegalStateException("User not authenticated"))
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Message is empty"))

        return try {
            val data = mapOf(
                "sender" to SupportMessage.SENDER_USER,
                "text" to trimmed,
                "createdAt" to Timestamp.now()
            )
            collection.add(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

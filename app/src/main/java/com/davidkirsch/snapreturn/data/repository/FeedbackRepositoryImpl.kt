package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.FeedbackReport
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of [FeedbackRepository] using Firebase Firestore.
 */
@Singleton
class FeedbackRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : FeedbackRepository {

    private val userId: String?
        get() = auth.currentUser?.uid
    override suspend fun submitFeedback(report: FeedbackReport): Result<Unit> {
        return try {
            firestore.collection("bug_reports")
                .document(userId ?: "anonymous")
                .set(report)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.FeedbackReport
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of [FeedbackRepository] using Firebase Firestore.
 */
@Singleton
class FeedbackRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore
) : FeedbackRepository {

    override suspend fun submitFeedback(report: FeedbackReport): Result<Unit> {
        return try {
            firestore.collection("bug_reports")
                .add(report)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.FeedbackReport

/**
 * Repository interface for handling feedback and issue reports.
 */
interface FeedbackRepository {
    /**
     * Submits a feedback report to the backend.
     *
     * @param report The feedback report containing user input and metadata.
     * @return A [Result] indicating success or failure.
     */
    suspend fun submitFeedback(report: FeedbackReport): Result<Unit>
}

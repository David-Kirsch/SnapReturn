package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.AssistantMessage
import com.davidkirsch.snapreturn.domain.model.AssistantReply

/**
 * Talks to the SnapReturn Assistant (the `assistantChat` Cloud Function). The model,
 * prompts, knowledge base and daily limits all live server-side; this repository only
 * sends requests and maps the responses.
 */
interface AssistantRepository {

    /** The most recent messages in the user's conversation, oldest first. */
    suspend fun loadHistory(): Result<List<AssistantMessage>>

    /**
     * Asks the assistant a question. Fails with [com.davidkirsch.snapreturn.domain.model.AssistantDailyLimitException]
     * when the user has used all of today's questions.
     */
    suspend fun ask(question: String): Result<AssistantReply>

    /** Saves a thumbs up / down on an assistant reply, or clears it with null. */
    suspend fun rate(messageId: String, rating: AssistantMessage.Rating?): Result<Unit>

    /**
     * Reports an assistant reply (offensive, harmful, wrong…). The report goes to the
     * developer's review queue; it never opens a conversation with a person.
     */
    suspend fun report(
        messageId: String,
        reason: AssistantMessage.ReportReason,
        details: String?
    ): Result<Unit>

    /** Deletes the whole conversation. */
    suspend fun clearHistory(): Result<Unit>
}

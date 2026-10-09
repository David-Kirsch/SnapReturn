package com.davidkirsch.snapreturn.domain.model

/**
 * One message in the user's conversation with the SnapReturn Assistant (the in-app AI
 * chat). The conversation is stored server-side at `users/{userId}/assistantMessages` and
 * only ever read or written through the `assistantChat` Cloud Function.
 */
data class AssistantMessage(
    val id: String,
    val role: Role,
    val text: String,
    val createdAt: Long, // epoch millis
    val rating: Rating? = null
) {
    enum class Role { USER, ASSISTANT }

    /** The user's thumbs up / thumbs down on an assistant reply. */
    enum class Rating { UP, DOWN }

    val isFromUser: Boolean get() = role == Role.USER
}

/** The result of asking the assistant one question. */
data class AssistantReply(
    val question: AssistantMessage,
    val answer: AssistantMessage,
    val remainingToday: Int,
    val dailyLimit: Int
)

/** Thrown when the user has used all of today's questions for their plan. */
class AssistantDailyLimitException(val dailyLimit: Int?) :
    Exception("Daily assistant question limit reached")

package com.davidkirsch.snapreturn.domain.model

/**
 * A single message in a user's support chat thread with the developer.
 *
 * Stored at `users/{userId}/supportMessages/{messageId}`. User-sent messages are
 * relayed to the developer's Telegram by a Cloud Function; developer replies (sent
 * from Telegram) are written back into this same subcollection by the webhook
 * Cloud Function, which is how they show up here in real time.
 */
data class SupportMessage(
    val id: String = "",
    val sender: String = SENDER_USER, // SENDER_USER or SENDER_ADMIN
    val text: String = "",
    val createdAt: Long = 0L // epoch millis
) {
    companion object {
        const val SENDER_USER = "user"
        const val SENDER_ADMIN = "admin"
    }
}

package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.SupportMessage
import kotlinx.coroutines.flow.Flow

/**
 * Handles the user-facing side of the in-app support chat.
 *
 * Writing a message here just appends it to Firestore -- the actual relay to the
 * developer's phone (via Telegram) and the routing of replies back happen entirely
 * server-side (see `relaySupportMessageToTelegram` / `telegramWebhook` in
 * functions/index.js). This repository only ever talks to Firestore.
 */
interface SupportChatRepository {

    /**
     * Real-time stream of the current user's support chat thread, oldest first.
     * Path: users/{userId}/supportMessages
     */
    fun getMessagesFlow(): Flow<List<SupportMessage>>

    /**
     * Sends a message from the user to the developer.
     */
    suspend fun sendMessage(text: String): Result<Unit>
}

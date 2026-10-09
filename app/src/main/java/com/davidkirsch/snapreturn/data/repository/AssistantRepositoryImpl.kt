package com.davidkirsch.snapreturn.data.repository

import com.davidkirsch.snapreturn.domain.model.AssistantDailyLimitException
import com.davidkirsch.snapreturn.domain.model.AssistantMessage
import com.davidkirsch.snapreturn.domain.model.AssistantReply
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [AssistantRepository] backed by the `assistantChat` callable Cloud Function.
 */
@Singleton
class AssistantRepositoryImpl @Inject constructor(
    private val functions: FirebaseFunctions
) : AssistantRepository {

    private val assistantChat
        get() = functions.getHttpsCallable(FUNCTION_NAME).withTimeout(90, TimeUnit.SECONDS)

    override suspend fun loadHistory(): Result<List<AssistantMessage>> = runCatching {
        val data = call(mapOf("action" to "history"))
        (data["messages"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.toMessage() }
    }

    override suspend fun ask(question: String): Result<AssistantReply> = try {
        val data = call(mapOf("action" to "send", "text" to question))
        val asked = (data["userMessage"] as? Map<*, *>)?.toMessage()
        val answer = (data["reply"] as? Map<*, *>)?.toMessage()
        if (asked == null || answer == null) {
            Result.failure(IllegalStateException("Malformed assistant response"))
        } else {
            Result.success(
                AssistantReply(
                    question = asked,
                    answer = answer,
                    remainingToday = (data["remainingToday"] as? Number)?.toInt() ?: 0,
                    dailyLimit = (data["dailyLimit"] as? Number)?.toInt() ?: 0
                )
            )
        }
    } catch (e: FirebaseFunctionsException) {
        android.util.Log.e(TAG, "assistantChat send failed: code=${e.code} message=${e.message}", e)
        if (e.code == FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED) {
            val limit = ((e.details as? Map<*, *>)?.get("dailyLimit") as? Number)?.toInt()
            Result.failure(AssistantDailyLimitException(limit))
        } else {
            Result.failure(e)
        }
    } catch (e: Exception) {
        android.util.Log.e(TAG, "assistantChat send failed", e)
        Result.failure(e)
    }

    override suspend fun rate(messageId: String, rating: AssistantMessage.Rating?): Result<Unit> =
        runCatching {
            call(
                mapOf(
                    "action" to "rate",
                    "messageId" to messageId,
                    "rating" to rating?.name?.lowercase()
                )
            )
            Unit
        }

    override suspend fun report(
        messageId: String,
        reason: AssistantMessage.ReportReason,
        details: String?
    ): Result<Unit> = runCatching {
        call(
            mapOf(
                "action" to "report",
                "messageId" to messageId,
                "reason" to reason.apiValue,
                "details" to details?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
        Unit
    }.onFailure { android.util.Log.e(TAG, "assistantChat report failed", it) }

    override suspend fun clearHistory(): Result<Unit> = runCatching {
        call(mapOf("action" to "clear"))
        Unit
    }

    private suspend fun call(payload: Map<String, Any?>): Map<*, *> {
        val result = assistantChat.call(payload).await()
        return result.getData() as? Map<*, *> ?: emptyMap<String, Any?>()
    }

    private fun Map<*, *>.toMessage(): AssistantMessage? {
        val id = this["id"] as? String ?: return null
        val text = this["text"] as? String ?: return null
        return AssistantMessage(
            id = id,
            role = if (this["role"] == "assistant") AssistantMessage.Role.ASSISTANT else AssistantMessage.Role.USER,
            text = text,
            createdAt = (this["createdAt"] as? Number)?.toLong() ?: 0L,
            rating = when (this["rating"]) {
                "up" -> AssistantMessage.Rating.UP
                "down" -> AssistantMessage.Rating.DOWN
                else -> null
            },
            reported = this["reported"] == true
        )
    }

    private companion object {
        const val TAG = "AssistantRepo"
        const val FUNCTION_NAME = "assistantChat"
    }
}

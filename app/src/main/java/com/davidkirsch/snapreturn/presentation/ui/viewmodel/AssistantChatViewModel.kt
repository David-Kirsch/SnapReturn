package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.repository.AssistantRepository
import com.davidkirsch.snapreturn.domain.model.AssistantDailyLimitException
import com.davidkirsch.snapreturn.domain.model.AssistantMessage
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AssistantChatUiState(
    val messages: List<AssistantMessage> = emptyList(),
    val inputText: String = "",
    val isLoadingHistory: Boolean = true,
    /** True while waiting for the assistant's reply. */
    val isThinking: Boolean = false,
    val error: String? = null,
    /** Set when today's questions are used up; holds the limit when the server sent it. */
    val dailyLimitReached: Boolean = false,
    val dailyLimit: Int? = null,
    /** False until the user accepts the one-time notice that questions are sent to Google's Gemini. */
    val aiNoticeAccepted: Boolean = true,
    /** Short confirmation to show once (e.g. after a report), then cleared via [AssistantChatViewModel.onNoticeShown]. */
    val transientMessage: String? = null
) {
    val canSend: Boolean
        get() = inputText.isNotBlank() && !isThinking && !dailyLimitReached && aiNoticeAccepted
}

@HiltViewModel
class AssistantChatViewModel @Inject constructor(
    private val assistantRepository: AssistantRepository,
    private val preferenceManager: PreferenceManager,
    private val analyticsManager: AnalyticsManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AssistantChatUiState(aiNoticeAccepted = preferenceManager.assistantAiNoticeAccepted)
    )
    val uiState: StateFlow<AssistantChatUiState> = _uiState.asStateFlow()

    init {
        loadHistory()
    }

    private fun loadHistory() {
        viewModelScope.launch {
            val result = assistantRepository.loadHistory()
            _uiState.update { state ->
                state.copy(
                    // Keep anything sent while history was still loading.
                    messages = result.getOrDefault(emptyList()) + state.messages,
                    isLoadingHistory = false
                )
            }
        }
    }

    fun onInputChange(text: String) {
        _uiState.update { it.copy(inputText = text, error = null) }
    }

    /** Sends [suggestion] when given (a tapped starter question), otherwise the typed text. */
    fun send(suggestion: String? = null) {
        val state = _uiState.value
        val text = (suggestion ?: state.inputText).trim()
        if (text.isEmpty() || state.isThinking || state.dailyLimitReached || !state.aiNoticeAccepted) return

        // Show the question right away; it's swapped for the saved copy once the reply arrives.
        val pending = AssistantMessage(
            id = PENDING_ID_PREFIX + System.currentTimeMillis(),
            role = AssistantMessage.Role.USER,
            text = text,
            createdAt = System.currentTimeMillis()
        )
        _uiState.update {
            it.copy(
                messages = it.messages + pending,
                inputText = if (suggestion == null) "" else it.inputText,
                isThinking = true,
                error = null
            )
        }

        analyticsManager.logAssistantQuestionSent(fromSuggestion = suggestion != null)

        viewModelScope.launch {
            val result = assistantRepository.ask(text)
            result.fold(
                onSuccess = { analyticsManager.logAssistantAnswerReceived() },
                onFailure = { error ->
                    analyticsManager.logAssistantError(
                        if (error is AssistantDailyLimitException) "daily_limit" else "error"
                    )
                }
            )
            _uiState.update { current ->
                val withoutPending = current.messages.filterNot { it.id == pending.id }
                result.fold(
                    onSuccess = { reply ->
                        current.copy(
                            messages = withoutPending + reply.question + reply.answer,
                            isThinking = false
                        )
                    },
                    onFailure = { error ->
                        val restoredInput = if (suggestion == null) text else current.inputText
                        if (error is AssistantDailyLimitException) {
                            current.copy(
                                messages = withoutPending,
                                inputText = restoredInput,
                                isThinking = false,
                                dailyLimitReached = true,
                                dailyLimit = error.dailyLimit
                            )
                        } else {
                            current.copy(
                                messages = withoutPending,
                                inputText = restoredInput,
                                isThinking = false,
                                error = "The assistant couldn't answer right now. Check your connection and try again."
                            )
                        }
                    }
                )
            }
        }
    }

    /** Tapping the same thumb again clears the rating. */
    fun rate(message: AssistantMessage, rating: AssistantMessage.Rating) {
        if (message.isFromUser || message.id.startsWith(PENDING_ID_PREFIX)) return
        val newRating = if (message.rating == rating) null else rating
        setRating(message.id, newRating)
        analyticsManager.logAssistantReplyRated(newRating?.name?.lowercase() ?: "cleared")

        viewModelScope.launch {
            assistantRepository.rate(message.id, newRating).onFailure {
                setRating(message.id, message.rating)
            }
        }
    }

    private fun setRating(messageId: String, rating: AssistantMessage.Rating?) {
        _uiState.update { state ->
            state.copy(messages = state.messages.map { if (it.id == messageId) it.copy(rating = rating) else it })
        }
    }

    /** The user tapped Continue on the one-time AI data notice. */
    fun acceptAiNotice() {
        preferenceManager.assistantAiNoticeAccepted = true
        analyticsManager.logAssistantNoticeAccepted()
        _uiState.update { it.copy(aiNoticeAccepted = true) }
    }

    /** Reports an assistant reply to the developer's review queue. */
    fun report(message: AssistantMessage, reason: AssistantMessage.ReportReason, details: String?) {
        if (message.isFromUser || message.reported || message.id.startsWith(PENDING_ID_PREFIX)) return
        setReported(message.id, true)
        analyticsManager.logAssistantReplyReported(reason.apiValue)
        viewModelScope.launch {
            assistantRepository.report(message.id, reason, details).fold(
                onSuccess = {
                    _uiState.update { it.copy(transientMessage = "Thanks. This reply was reported for review.") }
                },
                onFailure = {
                    setReported(message.id, false)
                    _uiState.update { it.copy(transientMessage = "Couldn't send the report. Try again.") }
                }
            )
        }
    }

    fun onNoticeShown() {
        _uiState.update { it.copy(transientMessage = null) }
    }

    private fun setReported(messageId: String, reported: Boolean) {
        _uiState.update { state ->
            state.copy(messages = state.messages.map { if (it.id == messageId) it.copy(reported = reported) else it })
        }
    }

    fun clearChat() {
        val previous = _uiState.value.messages
        analyticsManager.logAssistantChatCleared()
        _uiState.update { it.copy(messages = emptyList(), error = null) }
        viewModelScope.launch {
            assistantRepository.clearHistory().onFailure {
                _uiState.update {
                    it.copy(messages = previous, error = "Couldn't clear the chat. Try again.")
                }
            }
        }
    }

    private companion object {
        const val PENDING_ID_PREFIX = "pending-"
    }
}

package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.repository.SupportChatRepository
import com.davidkirsch.snapreturn.domain.model.SupportMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SupportChatUiState(
    val inputText: String = "",
    val isSending: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class SupportChatViewModel @Inject constructor(
    private val supportChatRepository: SupportChatRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(SupportChatUiState())
    val uiState: StateFlow<SupportChatUiState> = _uiState.asStateFlow()

    val messages: StateFlow<List<SupportMessage>> = supportChatRepository.getMessagesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onInputChange(text: String) {
        _uiState.value = _uiState.value.copy(inputText = text, error = null)
    }

    /**
     * Marks all messages currently loaded as seen, so the unread red dot on the
     * Settings screen's chat bubble FAB clears. Safe to call repeatedly (e.g. every
     * time the message list changes while this screen is open).
     */
    fun markMessagesSeen() {
        val latestEpochMillis = messages.value.maxOfOrNull { it.createdAt } ?: return
        if (latestEpochMillis > preferenceManager.lastSeenSupportMessageEpochMillis) {
            preferenceManager.lastSeenSupportMessageEpochMillis = latestEpochMillis
        }
    }

    fun sendMessage() {
        val text = _uiState.value.inputText.trim()
        if (text.isEmpty() || _uiState.value.isSending) return

        // Clear the input immediately so the UI feels responsive; restore it if the send fails.
        _uiState.value = _uiState.value.copy(inputText = "", isSending = true, error = null)

        viewModelScope.launch {
            val result = supportChatRepository.sendMessage(text)
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(isSending = false)
            } else {
                _uiState.value = _uiState.value.copy(
                    inputText = text,
                    isSending = false,
                    error = "Couldn't send your message. Please check your connection and try again."
                )
            }
        }
    }
}

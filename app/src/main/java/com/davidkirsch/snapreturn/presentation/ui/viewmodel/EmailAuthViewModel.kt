package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.repository.AuthRepository
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.domain.usecase.SyncCloudReceiptsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EmailAuthState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val isSuccess: Boolean = false,
    val isCollision: Boolean = false,
    val resetSentMessage: String? = null
)

@HiltViewModel
class EmailAuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val billingRepository: BillingRepository,
    private val syncCloudReceiptsUseCase: SyncCloudReceiptsUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(EmailAuthState())
    val uiState: StateFlow<EmailAuthState> = _uiState.asStateFlow()

    private val _loginSuccessEvent = MutableSharedFlow<Unit>()
    val loginSuccessEvent = _loginSuccessEvent.asSharedFlow()

    // --- Merge Flow State ---
    private val _showMergeDialog = MutableStateFlow(false)
    val showMergeDialog: StateFlow<Boolean> = _showMergeDialog.asStateFlow()

    private val _pendingMergeEmail = MutableStateFlow<String?>(null)
    val pendingMergeEmail: StateFlow<String?> = _pendingMergeEmail.asStateFlow()

    private var pendingCredentials: Pair<String, String>? = null
    // ------------------------

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            
            // Check if guest has data that needs merging
            if (authRepository.hasGuestData()) {
                android.util.Log.d("EmailAuthViewModel", "Guest has data. Pausing flow for merge confirmation.")
                pendingCredentials = email to password
                _pendingMergeEmail.value = email
                _showMergeDialog.value = true
                _uiState.value = _uiState.value.copy(isLoading = false)
            } else {
                executeSignIn(email, password)
            }
        }
    }

    private suspend fun executeSignIn(email: String, password: String) {
        val result = authRepository.signInWithEmail(email, password)
        handleSignInResult(result)
    }

    fun onConfirmMerge() {
        val (email, password) = pendingCredentials ?: return
        _showMergeDialog.value = false
        _uiState.value = _uiState.value.copy(isLoading = true)
        
        viewModelScope.launch {
            val result = authRepository.signInAndMergeWithEmail(email, password)
            handleSignInResult(result)
            clearPendingMergeState()
        }
    }

    fun onCancelMerge() {
        clearPendingMergeState()
        _showMergeDialog.value = false
    }

    fun onKeepSeparate() {
        android.util.Log.d("EmailAuthViewModel", "User chose to keep items separate. Canceling sign-in and remaining anonymous.")
        clearPendingMergeState()
        _showMergeDialog.value = false
        _uiState.value = _uiState.value.copy(isLoading = false)
    }

    private suspend fun handleSignInResult(result: Result<com.google.firebase.auth.FirebaseUser>) {
        result.onSuccess {
            viewModelScope.launch {
                try {
                    authRepository.syncProfilePhoto()
                } catch (e: Exception) {}
                syncCloudReceiptsUseCase.execute()
                billingRepository.refreshSubscription()
                _loginSuccessEvent.emit(Unit)
                _uiState.value = _uiState.value.copy(isLoading = false, isSuccess = true)
            }
        }.onFailure { error ->
            _uiState.value = _uiState.value.copy(isLoading = false, error = error.message)
        }
    }

    private fun clearPendingMergeState() {
        pendingCredentials = null
        _pendingMergeEmail.value = null
    }

    fun signUp(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null, isCollision = false)
            val result = authRepository.signUpWithEmail(email, password)
            result.onSuccess {
                viewModelScope.launch {
                    try {
                        authRepository.syncProfilePhoto()
                    } catch (e: Exception) {}
                    syncCloudReceiptsUseCase.execute()
                    billingRepository.refreshSubscription()
                    _loginSuccessEvent.emit(Unit)
                    _uiState.value = _uiState.value.copy(isLoading = false, isSuccess = true)
                }
            }.onFailure { error ->
                if (error is com.google.firebase.auth.FirebaseAuthUserCollisionException) {
                    _uiState.value = _uiState.value.copy(isLoading = false, isCollision = true)
                } else {
                    _uiState.value = _uiState.value.copy(isLoading = false, error = error.message)
                }
            }
        }
    }

    fun sendPasswordReset(email: String) {
        if (email.isBlank()) {
            _uiState.value = _uiState.value.copy(error = "Please enter your email address to reset password.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null, resetSentMessage = null)
            val result = authRepository.sendPasswordResetEmail(email)
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    resetSentMessage = "Password reset link sent to $email. Please check your inbox or spam folder if you can't find it."
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = error.message ?: "Failed to send reset email."
                )
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null, isCollision = false, resetSentMessage = null)
    }
}

package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.repository.AuthRepository
import com.davidkirsch.snapreturn.domain.usecase.SyncCloudReceiptsUseCase
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.presentation.auth.GoogleAuthManager
import com.davidkirsch.snapreturn.presentation.utils.DeadlineReminderWorker
import com.google.firebase.auth.FirebaseUser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class UserAuthState {
    object Unauthenticated : UserAuthState()
    data class Guest(val user: FirebaseUser) : UserAuthState()
    data class Authenticated(val user: FirebaseUser) : UserAuthState()
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferenceManager: PreferenceManager,
    private val googleAuthManager: GoogleAuthManager,
    private val authRepository: AuthRepository,
    private val syncCloudReceiptsUseCase: SyncCloudReceiptsUseCase,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val authState: StateFlow<UserAuthState> = authRepository.authStateFlow
        .map { user ->
            android.util.Log.d("SettingsViewModel", "Auth State Update - Email: ${user?.email}, isAnon: ${user?.isAnonymous}")
            when {
                user == null -> UserAuthState.Unauthenticated
                user.isAnonymous -> UserAuthState.Guest(user)
                else -> UserAuthState.Authenticated(user)
            }
        }
        .stateIn(
            viewModelScope, 
            SharingStarted.WhileSubscribed(5000), 
            authRepository.currentUser?.let { 
                if (it.isAnonymous) UserAuthState.Guest(it) else UserAuthState.Authenticated(it) 
            } ?: UserAuthState.Unauthenticated
        )

    private val _isAuthenticating = MutableStateFlow(false)
    val isAuthenticating: StateFlow<Boolean> = _isAuthenticating.asStateFlow()

    val remindersEnabled: StateFlow<Boolean> = preferenceManager.remindersEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.remindersEnabled)

    val remindersDaysBefore: StateFlow<Int> = preferenceManager.remindersDaysBeforeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.remindersDaysBefore)

    val reminderHour: StateFlow<Int> = preferenceManager.reminderHourFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.reminderHour)

    val reminderMinute: StateFlow<Int> = preferenceManager.reminderMinuteFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.reminderMinute)

    val priorityHighThreshold: StateFlow<Int> = preferenceManager.priorityHighThresholdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.priorityHighThreshold)

    val priorityMediumThreshold: StateFlow<Int> = preferenceManager.priorityMediumThresholdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.priorityMediumThreshold)

    fun toggleReminders(enabled: Boolean) {
        preferenceManager.remindersEnabled = enabled
        if (enabled) {
            scheduleReminder()
        } else {
            // Optional: cancel work if disabled
        }
    }

    fun setRemindersDaysBefore(days: Int) {
        preferenceManager.remindersDaysBefore = days
    }

    fun setPriorityHighThreshold(amount: Int) {
        preferenceManager.priorityHighThreshold = amount
    }

    fun setPriorityMediumThreshold(amount: Int) {
        preferenceManager.priorityMediumThreshold = amount
    }

    fun setReminderTime(hour: Int, minute: Int) {
        preferenceManager.reminderHour = hour
        preferenceManager.reminderMinute = minute
        if (preferenceManager.remindersEnabled) {
            scheduleReminder()
        }
    }

    fun resetOnboarding() {
        preferenceManager.onboardingCompleted = false
    }

    fun signInWithGoogle(activityContext: Context) {
        viewModelScope.launch {
            _isAuthenticating.value = true
            try {
                // 1. Get Web Client ID from resources
                val webClientId = context.getString(com.davidkirsch.snapreturn.R.string.default_web_client_id)
                
                // 2. Obtain Google ID Token from Credential Manager
                val idToken = googleAuthManager.getGoogleIdToken(webClientId)
                android.util.Log.d("SettingsViewModel", "Google ID Token obtained: ${idToken != null}")
                
                if (idToken != null) {
                    // 3. Delegate sign-in/linking logic to Repository
                    val result = authRepository.signInWithGoogle(idToken)
                    android.util.Log.d("SettingsViewModel", "Sign-in result: ${result.isSuccess}")
                    
                    result.onSuccess {
                        android.util.Log.i("SettingsViewModel", "Sign-in successful. Triggering cloud sync.")
                        syncCloudReceiptsUseCase.execute()
                    }
                    
                    result.onFailure { error ->
                        android.util.Log.e("SettingsViewModel", "Sign-in failed: ${error.message}", error)
                        viewModelScope.launch {
                            // Using context to show a toast on failure
                            android.widget.Toast.makeText(context, "Sign-in failed: ${error.message}", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                } else {
                    android.util.Log.w("SettingsViewModel", "No ID Token returned from GoogleAuthManager")
                }
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Sign-in failed", e)
            } finally {
                _isAuthenticating.value = false
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            _isAuthenticating.value = true
            try {
                authRepository.signOut()
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Sign-out failed", e)
            } finally {
                _isAuthenticating.value = false
            }
        }
    }

    /**
     * Synchronizes all receipts from Cloud Firestore to local storage.
     */
    fun syncWithCloud() {
        viewModelScope.launch {
            _isAuthenticating.value = true
            try {
                syncCloudReceiptsUseCase.execute()
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Cloud sync failed", e)
            } finally {
                _isAuthenticating.value = false
            }
        }
    }

    fun hasCalendarPermissions() = preferenceManager.remindersEnabled && preferenceManager.remindersDaysBefore > 0 // Placeholder logic, actual check in UI

    private fun scheduleReminder() {
        DeadlineReminderWorker.scheduleDaily(
            context,
            preferenceManager.reminderHour,
            preferenceManager.reminderMinute
        )
    }
}

package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.repository.AuthRepository
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.domain.usecase.SyncCloudReceiptsUseCase
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.repository.StorageRepository
import android.net.Uri
import androidx.core.net.toUri
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.tasks.await
import com.davidkirsch.snapreturn.data.model.CountryLocationConfig
import com.davidkirsch.snapreturn.data.repository.FirestoreRepository
import com.davidkirsch.snapreturn.presentation.auth.GoogleAuthManager
import com.davidkirsch.snapreturn.presentation.utils.DeadlineReminderWorker
import com.google.firebase.auth.FirebaseUser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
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
    val preferenceManager: PreferenceManager,
    private val googleAuthManager: GoogleAuthManager,
    private val authRepository: AuthRepository,
    private val billingRepository: BillingRepository,
    private val syncCloudReceiptsUseCase: SyncCloudReceiptsUseCase,
    private val storageRepository: StorageRepository,
    private val firestoreRepository: FirestoreRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    init {
        viewModelScope.launch {
            val existingPhotoFile = context.filesDir.listFiles { _, name -> name.startsWith("profile_photo_") }?.maxByOrNull { it.lastModified() }
            if (existingPhotoFile != null && existingPhotoFile.exists()) {
                if (preferenceManager.profilePhotoUri.isNullOrEmpty()) {
                    preferenceManager.profilePhotoUri = existingPhotoFile.toUri().toString()
                }
            } else {
                authRepository.currentUser?.photoUrl?.let { photoUri ->
                    if (preferenceManager.profilePhotoUri.isNullOrEmpty()) {
                        preferenceManager.profilePhotoUri = photoUri.toString()
                    }
                }
            }
        }
    }

    private var previousWasAnonymous: Boolean? = null

    val authState: StateFlow<UserAuthState> = authRepository.authStateFlow
        .map { user ->
            android.util.Log.d("SettingsViewModel", "Auth State Update - Email: ${user?.email}, isAnon: ${user?.isAnonymous}")
            if (user != null) {
                val isAnon = user.isAnonymous
                val wasAnon = previousWasAnonymous
                previousWasAnonymous = isAnon

                viewModelScope.launch {
                    val photoUrl = authRepository.syncProfilePhoto()
                    if (!photoUrl.isNullOrEmpty()) {
                        if (wasAnon == true && !isAnon) {
                            context.filesDir.listFiles { _, name -> name.startsWith("profile_photo_") }?.forEach { file ->
                                file.delete()
                            }
                        }
                        preferenceManager.profilePhotoUri = photoUrl
                    } else if (wasAnon == true && !isAnon) {
                        context.filesDir.listFiles { _, name -> name.startsWith("profile_photo_") }?.forEach { file ->
                            file.delete()
                        }
                        preferenceManager.profilePhotoUri = null
                    }
                }
            }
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

    private val _loginSuccessEvent = MutableSharedFlow<Unit>()
    val loginSuccessEvent = _loginSuccessEvent.asSharedFlow()

    // --- Merge Flow State ---
    private val _showMergeDialog = MutableStateFlow(false)
    val showMergeDialog: StateFlow<Boolean> = _showMergeDialog.asStateFlow()

    private val _pendingMergeEmail = MutableStateFlow<String?>(null)
    val pendingMergeEmail: StateFlow<String?> = _pendingMergeEmail.asStateFlow()

    private var pendingIdToken: String? = null
    // ------------------------

    val remindersEnabled: StateFlow<Boolean> = preferenceManager.remindersEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.remindersEnabled)

    val searchIncludeGoogleShopping: StateFlow<Boolean> = preferenceManager.searchIncludeGoogleShoppingFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.searchIncludeGoogleShopping)

    val searchIncludeAmazon: StateFlow<Boolean> = preferenceManager.searchIncludeAmazonFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.searchIncludeAmazon)

    val swipeHintShown: StateFlow<Boolean> = preferenceManager.swipeHintShownFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.swipeHintShown)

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

    val profilePhotoUri: StateFlow<String?> = preferenceManager.profilePhotoUriFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.profilePhotoUri)

    val userLocationConfig: StateFlow<CountryLocationConfig> = preferenceManager.userLocationConfigFlow
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            CountryLocationConfig(
                preferenceManager.userLocationCode,
                preferenceManager.userLocationName,
                preferenceManager.userCountryIso,
                preferenceManager.userLanguageCode
            )
        )

    fun updateLocationConfig(config: CountryLocationConfig) {
        preferenceManager.setLocationConfig(config)
        viewModelScope.launch {
            try {
                firestoreRepository.updateUserLocationAndLanguage(
                    locationCode = config.locationCode,
                    languageCode = config.languageCode,
                    countryIso = config.countryIsoCode,
                    locationName = config.locationName
                )
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Failed to sync location config to Firestore", e)
            }
        }
    }

    fun setProfilePhotoUri(uriString: String?) {
        preferenceManager.profilePhotoUri = uriString
        if (!uriString.isNullOrEmpty() && authRepository.currentUser != null) {
            viewModelScope.launch {
                try {
                    val localUri = uriString.toUri()
                    val result = storageRepository.uploadProfilePhoto(localUri)
                    result.onSuccess { downloadUrl ->
                        authRepository.currentUser?.updateProfile(
                            UserProfileChangeRequest.Builder()
                                .setPhotoUri(Uri.parse(downloadUrl))
                                .build()
                        )?.await()
                        // Intentionally do not overwrite preferenceManager.profilePhotoUri with downloadUrl
                        // to keep displaying the local file URI instantly without flashing/reloading.
                    }
                } catch (e: Exception) {
                    android.util.Log.e("SettingsViewModel", "Failed to upload profile photo to storage", e)
                }
            }
        }
    }

    fun removeProfilePhoto() {
        preferenceManager.profilePhotoUri = null
        viewModelScope.launch {
            try {
                context.filesDir.listFiles { _, name -> name.startsWith("profile_photo_") }?.forEach { file ->
                    file.delete()
                }
                authRepository.currentUser?.updateProfile(
                    UserProfileChangeRequest.Builder()
                        .setPhotoUri(null)
                        .build()
                )?.await()
                storageRepository.deleteProfilePhoto()
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Failed to remove profile photo", e)
            }
        }
    }

    val firstLaunchEpochDay: Long
        get() = preferenceManager.firstLaunchEpochDay

    fun toggleReminders(enabled: Boolean) {
        preferenceManager.remindersEnabled = enabled
        if (enabled) {
            scheduleReminder()
        } else {
            // Optional: cancel work if disabled
        }
    }

    /**
     * Toggles Google Shopping as a product search source. Guarded against
     * leaving both sources off (the UI shouldn't let this happen, but a
     * user can't be left with a search that queries nothing). Synced to
     * Firestore so the background price-check jobs, which have no live
     * client session to ask, respect the same choice.
     */
    fun setSearchIncludeGoogleShopping(enabled: Boolean) {
        if (!enabled && !preferenceManager.searchIncludeAmazon) return
        preferenceManager.searchIncludeGoogleShopping = enabled
        syncSearchSourcePreferences()
    }

    /**
     * Toggles Amazon as a product search source. The UI is expected to
     * confirm the "results take up to a minute" disclaimer before calling
     * this with enabled=true; turning it off never needs confirmation.
     * Also guarded against leaving both sources off, and synced to
     * Firestore for the same reason as setSearchIncludeGoogleShopping.
     */
    fun setSearchIncludeAmazon(enabled: Boolean) {
        if (!enabled && !preferenceManager.searchIncludeGoogleShopping) return
        preferenceManager.searchIncludeAmazon = enabled
        syncSearchSourcePreferences()
    }

    private fun syncSearchSourcePreferences() {
        viewModelScope.launch {
            try {
                firestoreRepository.updateUserSearchSourcePreferences(
                    includeGoogleShopping = preferenceManager.searchIncludeGoogleShopping,
                    includeAmazon = preferenceManager.searchIncludeAmazon
                )
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Failed to sync search source preferences to Firestore", e)
            }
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
        preferenceManager.swipeHintShown = false
    }

    fun markSwipeHintShown() {
        preferenceManager.swipeHintShown = true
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
                    val email = extractEmailFromIdToken(idToken)
                    
                    // 3. Check if guest has data that needs merging
                    if (authRepository.hasGuestData()) {
                        android.util.Log.d("SettingsViewModel", "Guest has data. Pausing flow for merge confirmation.")
                        pendingIdToken = idToken
                        _pendingMergeEmail.value = email
                        _showMergeDialog.value = true
                        _isAuthenticating.value = false // Allow UI interaction
                    } else {
                        // 4. No data to merge, proceed with standard sign-in
                        completeSignIn(idToken)
                    }
                } else {
                    android.util.Log.w("SettingsViewModel", "No ID Token returned from GoogleAuthManager")
                    _isAuthenticating.value = false
                }
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Sign-in initialization failed", e)
                _isAuthenticating.value = false
            }
        }
    }

    fun onConfirmMerge() {
        val token = pendingIdToken ?: return
        _showMergeDialog.value = false
        _isAuthenticating.value = true
        
        viewModelScope.launch {
            try {
                // Merge handles both linking or copying data to an existing account
                val result = authRepository.signInAndMerge(token)
                handleSignInResult(result)
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Merge failed", e)
                _isAuthenticating.value = false
            } finally {
                clearPendingMergeState()
            }
        }
    }

    fun onKeepSeparate() {
        android.util.Log.d("SettingsViewModel", "User chose to keep items separate. Canceling sign-in and remaining anonymous.")
        clearPendingMergeState()
        _showMergeDialog.value = false
        _isAuthenticating.value = false
    }

    fun onCancelMerge() {
        clearPendingMergeState()
        _showMergeDialog.value = false
    }

    /**
     * Completes the sign-in without a merge dialog (either no data or already confirmed)
     */
    private suspend fun completeSignIn(idToken: String) {
        val result = authRepository.signInWithGoogle(idToken)
        handleSignInResult(result)
    }

    private suspend fun handleSignInResult(result: Result<FirebaseUser>) {
        android.util.Log.d("SettingsViewModel", "Sign-in result: ${result.isSuccess}")
        
        result.onSuccess { user ->
            viewModelScope.launch {
                android.util.Log.i("SettingsViewModel", "Sign-in successful. Triggering cloud sync.")
                val file = java.io.File(context.filesDir, "profile_photo.jpg")
                if (!file.exists()) {
                    user.photoUrl?.let { photoUri ->
                        preferenceManager.profilePhotoUri = photoUri.toString()
                    }
                }
                syncCloudReceiptsUseCase.execute()
                billingRepository.refreshSubscription()
                _loginSuccessEvent.emit(Unit)
            }
        }
        
        result.onFailure { error ->
            android.util.Log.e("SettingsViewModel", "Sign-in failed: ${error.message}", error)
            viewModelScope.launch {
                android.widget.Toast.makeText(context, "Sign-in failed: ${error.message}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
        _isAuthenticating.value = false
    }

    private fun clearPendingMergeState() {
        pendingIdToken = null
        _pendingMergeEmail.value = null
    }

    private fun extractEmailFromIdToken(idToken: String): String? {
        return try {
            val parts = idToken.split(".")
            if (parts.size < 2) return null
            val payload = parts[1]
            val decoded = String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE))
            val json = org.json.JSONObject(decoded)
            json.optString("email")
        } catch (e: Exception) {
            null
        }
    }

    fun signOut() {
        viewModelScope.launch {
            _isAuthenticating.value = true
            try {
                preferenceManager.profilePhotoUri = null
                context.filesDir.listFiles { _, name -> name.startsWith("profile_photo_") }?.forEach { file ->
                    file.delete()
                }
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

    // --- Delete Account State ---
    private val _showDeleteConfirmation = MutableStateFlow(false)
    val showDeleteConfirmation: StateFlow<Boolean> = _showDeleteConfirmation.asStateFlow()

    fun showDeleteConfirmation() {
        _showDeleteConfirmation.value = true
    }

    fun hideDeleteConfirmation() {
        _showDeleteConfirmation.value = false
    }

    fun deleteAccount() {
        viewModelScope.launch {
            _isAuthenticating.value = true
            try {
                val result = authRepository.deleteAccount()
                if (result.isSuccess) {
                    android.widget.Toast.makeText(context, "Account and data deleted successfully.", android.widget.Toast.LENGTH_LONG).show()
                } else {
                    val error = result.exceptionOrNull()
                    if (error is com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
                        android.widget.Toast.makeText(context, "Please sign in again to delete your account.", android.widget.Toast.LENGTH_LONG).show()
                    } else {
                        android.widget.Toast.makeText(context, "Failed to delete account: ${error?.message}", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Delete account failed", e)
            } finally {
                _isAuthenticating.value = false
                _showDeleteConfirmation.value = false
            }
        }
    }

    private fun scheduleReminder() {
        DeadlineReminderWorker.scheduleDaily(
            context,
            preferenceManager.reminderHour,
            preferenceManager.reminderMinute
        )
    }
}

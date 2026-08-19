package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.repository.AuthRepository
import com.davidkirsch.snapreturn.domain.usecase.SyncCloudReceiptsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val syncCloudReceiptsUseCase: SyncCloudReceiptsUseCase
) : ViewModel() {

    /**
     * Initializes authentication state and triggers cloud sync for authenticated users.
     */
    fun initialize() {
        viewModelScope.launch {
            // 1. Ensure user session is initialized (guest or permanent)
            val result = authRepository.initializeAuth()
            
            // 2. If already logged in as a permanent user, trigger cloud restore
            result.onSuccess { user ->
                if (!user.isAnonymous) {
                    syncCloudReceiptsUseCase.execute()
                }
            }
        }
    }
}

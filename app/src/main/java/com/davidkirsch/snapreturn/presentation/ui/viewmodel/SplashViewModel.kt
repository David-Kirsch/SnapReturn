package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.repository.AuthRepository
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.data.repository.StorePolicyRepository
import com.davidkirsch.snapreturn.domain.usecase.SyncCloudReceiptsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val syncCloudReceiptsUseCase: SyncCloudReceiptsUseCase,
    private val billingRepository: BillingRepository,
    private val storePolicyRepository: StorePolicyRepository
) : ViewModel() {

    /**
     * Initializes authentication state, triggers cloud sync, and starts billing connection.
     */
    fun initialize() {
        // Start billing connection immediately to have sub status ready
        billingRepository.startConnection()

        viewModelScope.launch {
            // Background sync store policies from Firebase
            launch {
                storePolicyRepository.syncPolicies()
            }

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

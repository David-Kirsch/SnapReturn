package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.local.dao.ReceiptDao
import com.davidkirsch.snapreturn.data.repository.AuthRepository
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.data.repository.StorePolicyRepository
import com.davidkirsch.snapreturn.domain.usecase.SyncCloudReceiptsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val syncCloudReceiptsUseCase: SyncCloudReceiptsUseCase,
    private val billingRepository: BillingRepository,
    private val storePolicyRepository: StorePolicyRepository,
    private val receiptDao: ReceiptDao,
    private val preferenceManager: PreferenceManager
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

            // People who already had items before the "first_item_added" analytics event
            // existed must not fire it on their next add -- it's meant to count new users'
            // first save. Mark it as already sent if this install has any items.
            launch {
                if (!preferenceManager.firstItemAddedLogged) {
                    val hasItems = try { receiptDao.getItemCount().first() > 0 } catch (e: Exception) { false }
                    if (hasItems) preferenceManager.firstItemAddedLogged = true
                }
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

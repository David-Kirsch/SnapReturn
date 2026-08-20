package com.davidkirsch.snapreturn.data.repository

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SyncManager - Coordinates real-time synchronization between Cloud Firestore and local Room database.
 * This ensures the app is "offline-first" but also "real-time synced".
 */
@Singleton
class SyncManager @Inject constructor(
    private val firestoreRepository: FirestoreRepository,
    private val localRepository: ReceiptRepository,
    private val authRepository: AuthRepository
) {
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Starts the real-time observer.
     * Whenever a change happens in Firestore, it updates the local Room database.
     */
    fun startRealTimeSync() {
        syncScope.launch {
            // Wait for a user to be authenticated
            authRepository.authStateFlow.collectLatest { user ->
                if (user != null) {
                    Log.d("SyncManager", "Starting Firestore observer for UID: ${user.uid}")
                    
                    // Collect the real-time flow from Firestore
                    firestoreRepository.getReceiptsFlow().collect { cloudReceipts ->
                        Log.d("SyncManager", "Received ${cloudReceipts.size} receipts from Firestore")
                        
                        // Sync cloud data to local Room
                        // We check existing IDs to avoid unnecessary overwrites, 
                        // though scanReceipt handle duplicates via Room's REPLACE strategy.
                        val localReceipts = localRepository.getAllReceipts().first()
                        val localIds = localReceipts.map { it.id }.toSet()
                        
                        for (receipt in cloudReceipts) {
                            // If it's a new receipt or if we want to ensure everything is latest
                            // (Since updates to existing receipts should also be synced)
                            localRepository.scanReceipt(receipt)
                        }
                    }
                } else {
                    Log.d("SyncManager", "No authenticated user. Observer idle.")
                }
            }
        }
    }
}

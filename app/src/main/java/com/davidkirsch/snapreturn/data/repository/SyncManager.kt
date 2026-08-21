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
                        Log.d("SyncManager", "Received ${cloudReceipts.size} receipts from Firestore. Checking for sync updates...")
                        
                        val cloudIds = cloudReceipts.map { it.id }.toSet()
                        val localReceipts = localRepository.getAllReceipts().first()
                        
                        Log.d("SyncManager", "Local state has ${localReceipts.size} receipts. Comparing IDs...")

                        // 1. Handle Deletions: Remove local receipts that no longer exist in Firestore
                        val itemsToDelete = localReceipts.filter { !cloudIds.contains(it.id) }
                        if (itemsToDelete.isNotEmpty()) {
                            Log.i("SyncManager", "Syncing ${itemsToDelete.size} deletions from cloud to local.")
                            for (localReceipt in itemsToDelete) {
                                Log.d("SyncManager", "Deleting local receipt ${localReceipt.id} (removed on another device)")
                                localRepository.deleteReceipt(localReceipt.id.toLongOrNull() ?: 0L)
                            }
                        }

                        // 2. Handle Upserts: Add or update receipts from Firestore
                        for (receipt in cloudReceipts) {
                            localRepository.scanReceipt(receipt)
                        }
                        Log.d("SyncManager", "Local sync complete.")
                    }
                } else {
                    Log.d("SyncManager", "No authenticated user. Observer idle.")
                }
            }
        }
    }
}

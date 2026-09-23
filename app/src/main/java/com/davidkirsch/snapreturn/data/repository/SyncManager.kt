package com.davidkirsch.snapreturn.data.repository

import android.util.Log
import com.davidkirsch.snapreturn.presentation.utils.CalendarSyncManager
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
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
    private val authRepository: AuthRepository,
    private val calendarSync: CalendarSyncManager,
    private val storageRepository: StorageRepository,
    private val preferenceManager: com.davidkirsch.snapreturn.data.local.PreferenceManager
) {
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Starts the real-time observer.
     * Whenever a change happens in Firestore, it updates the local Room database.
     */
    fun startRealTimeSync() {
        // Fetch remote configuration from Firebase Storage on startup
        fetchRemoteConfig()

        syncScope.launch {
            // Wait for a user to be authenticated
            authRepository.authStateFlow.collectLatest { user ->
                if (user != null) {
                    Log.d("SyncManager", "Starting Firestore observer for UID: ${user.uid}")
                    
                    // Re-fetch remote config now that an authenticated session exists
                    fetchRemoteConfig()

                    // Refresh FCM Token whenever auth state becomes active
                    refreshFcmToken()

                    // Sync user location and language to Firestore
                    syncUserLocationAndLanguage()

                    // Real-time observer for user document (synchronizes temporary price tracking expiry)
                    launch {
                        firestoreRepository.getUserDocFlow().collect { userDoc ->
                            val tempExpiry = (userDoc?.get("temporaryPriceTrackingUntil") as? Number)?.toLong() ?: 0L
                            preferenceManager.temporaryPriceTrackingExpiryMs = tempExpiry
                            Log.d("SyncManager", "Synced temporaryPriceTrackingUntil from cloud user doc: $tempExpiry")
                        }
                    }

                    var knownCloudIds: Set<String>? = null

                    // Collect the real-time flow from Firestore
                    firestoreRepository.getReceiptsFlow().collect { cloudReceipts ->
                        Log.d("SyncManager", "Received ${cloudReceipts.size} receipts from Firestore. Checking for sync updates...")
                        
                        val cloudIds = cloudReceipts.map { it.id }.toSet()
                        val localReceipts = localRepository.getAllReceipts().first()
                        
                        Log.d("SyncManager", "Local state has ${localReceipts.size} receipts. Comparing IDs...")

                        // 1. Handle Deletions: Remove local receipts that no longer exist in Firestore
                        // ONLY delete if the item was previously known to exist in Firestore during this active session
                        if (knownCloudIds != null) {
                            val deletedCloudIds = knownCloudIds!! - cloudIds
                            if (deletedCloudIds.isNotEmpty()) {
                                val itemsToDelete = localReceipts.filter { deletedCloudIds.contains(it.id) }
                                if (itemsToDelete.isNotEmpty()) {
                                    Log.i("SyncManager", "Syncing ${itemsToDelete.size} deletions from cloud to local.")
                                    for (localReceipt in itemsToDelete) {
                                        Log.d("SyncManager", "Deleting local receipt ${localReceipt.id} (removed on another device)")
                                        localRepository.deleteReceipt(localReceipt.id.toLongOrNull() ?: 0L)
                                    }
                                }
                            }
                        }

                        knownCloudIds = cloudIds

                        // 2. Handle Upserts: Add or update receipts from Firestore
                        for (receipt in cloudReceipts) {
                            val localReceipt = localRepository.getReceiptById(receipt.id.toLongOrNull() ?: 0L).first()
                            
                            // ONLY update local if cloud is strictly newer to prevent "echo" glitch
                            if (localReceipt == null || receipt.updatedAt > localReceipt.updatedAt) {
                                Log.i("SyncManager", "Updating local receipt ${receipt.merchantName} from cloud (Cloud: ${receipt.updatedAt}, Local: ${localReceipt?.updatedAt ?: 0})")
                                localRepository.scanReceipt(receipt)
                            } else {
                                // Check if items specifically need updating (e.g. stockImageUrl or price tracking fields changed)
                                val itemsNeedUpdate = receipt.items.any { cloudItem ->
                                    val localItem = localReceipt.items.find { it.id == cloudItem.id }
                                    localItem != null && (
                                        cloudItem.stockImageUrl != localItem.stockImageUrl || 
                                        cloudItem.lastAlertedPrice != localItem.lastAlertedPrice ||
                                        cloudItem.lastAlertedMerchant != localItem.lastAlertedMerchant ||
                                        cloudItem.lastAlertedUrl != localItem.lastAlertedUrl ||
                                        cloudItem.lastAlertedListingsJson != localItem.lastAlertedListingsJson ||
                                        cloudItem.marketListings != localItem.marketListings ||
                                        cloudItem.productId != localItem.productId ||
                                        cloudItem.blacklistedProductIds != localItem.blacklistedProductIds ||
                                        cloudItem.priceTrackingActive != localItem.priceTrackingActive ||
                                        cloudItem.priceTrackingUntil != localItem.priceTrackingUntil
                                    )
                                }

                                if (itemsNeedUpdate) {
                                    Log.i("SyncManager", "Updating local receipt ${receipt.merchantName} from cloud because items changed (e.g. stockImageUrl)")
                                    localRepository.scanReceipt(receipt)
                                } else {
                                    Log.d("SyncManager", "Skipping local update for ${receipt.merchantName}, local is already up to date.")
                                }
                            }
                        }

                        // 3. Post-sync Calendar Check: Ensure missing calendar events are created
                        if (calendarSync.hasCalendarPermissions()) {
                            val unreturnedItems = localRepository.getAllUnreturnedItems().first()
                            val unSyncedItems = unreturnedItems.filter { it.calendarEventId == null && (it.returnPolicyDays ?: -1) >= 0 && it.returnDeadlineDate != null }
                            if (unSyncedItems.isNotEmpty()) {
                                val syncedItems = mutableListOf<com.davidkirsch.snapreturn.domain.model.ReceiptItem>()
                                for (item in unSyncedItems) {
                                    val eventId = calendarSync.upsertReturnDeadlineEvent(item)
                                    if (eventId != null) {
                                        syncedItems.add(item.copy(calendarEventId = eventId))
                                    }
                                }
                                if (syncedItems.isNotEmpty()) {
                                    localRepository.updateReceiptItems(syncedItems)
                                    calendarSync.notifyCalendarChanged(showToast = false)
                                }
                            }
                        }

                        Log.d("SyncManager", "Local sync complete.")
                    }
                } else {
                    Log.d("SyncManager", "No authenticated user. Observer idle.")
                }
            }
        }
    }

    /**
     * Fetches the current FCM token and updates it in Firestore.
     */
    private fun refreshFcmToken() {
        syncScope.launch {
            try {
                val token = FirebaseMessaging.getInstance().token.await()
                firestoreRepository.updateFcmToken(token)
                Log.d("SyncManager", "FCM Token updated successfully.")
            } catch (e: Exception) {
                Log.e("SyncManager", "Failed to refresh FCM Token", e)
            }
        }
    }

    /**
     * Fetches remote app configuration JSON from Firebase Storage and updates local preferences.
     */
    fun fetchRemoteConfig(configPath: String = "config/app_config.json") {
        syncScope.launch {
            try {
                val result = storageRepository.fetchAppConfig(configPath)
                result.onSuccess { config ->
                    preferenceManager.maxActiveItemsSubscribed = config.getMaxActiveItems(isSubscribed = true)
                    preferenceManager.maxActiveItemsFree = config.getMaxActiveItems(isSubscribed = false)
                    preferenceManager.supportChatEnabled = config.supportChatEnabled ?: false
                    Log.d("SyncManager", "Remote config fetched successfully: maxSubscribed=${preferenceManager.maxActiveItemsSubscribed}, maxFree=${preferenceManager.maxActiveItemsFree}, supportChatEnabled=${preferenceManager.supportChatEnabled}")
                }.onFailure { e ->
                    Log.w("SyncManager", "Failed to fetch remote config from Firebase Storage (using cached values)", e)
                }
            } catch (e: Exception) {
                Log.e("SyncManager", "Error fetching remote config from Firebase Storage", e)
            }
        }
    }

    /**
     * Syncs user's current location and language preferences to Firestore user profile.
     */
    private fun syncUserLocationAndLanguage() {
        syncScope.launch {
            try {
                firestoreRepository.updateUserLocationAndLanguage(
                    locationCode = preferenceManager.userLocationCode,
                    languageCode = preferenceManager.userLanguageCode,
                    countryIso = preferenceManager.userCountryIso,
                    locationName = preferenceManager.userLocationName
                )
                Log.d("SyncManager", "User location and language synced to Firestore.")
            } catch (e: Exception) {
                Log.e("SyncManager", "Failed to sync user location to Firestore", e)
            }
        }
    }
}

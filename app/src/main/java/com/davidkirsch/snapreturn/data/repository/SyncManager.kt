package com.davidkirsch.snapreturn.data.repository

import android.util.Log
import com.davidkirsch.snapreturn.presentation.utils.CalendarSyncManager
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.domain.model.PriceDropSavingsEvent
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

                            // Log any newly-detected price drop to the savings history ledger
                            // BEFORE writing the cloud state locally -- independent of whether
                            // this tick ends up as a full scanReceipt() or a no-op below, so it
                            // runs on every sync tick and relies on maybeLogPriceDropSavings'
                            // own DB-backed dedupe rather than on which branch fires.
                            receipt.items.forEach { cloudItem -> maybeLogPriceDropSavings(cloudItem) }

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
                                        cloudItem.matchStatus != localItem.matchStatus ||
                                        cloudItem.pendingMatchJson != localItem.pendingMatchJson ||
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
                    preferenceManager.assistantChatEnabled = config.assistantChatEnabled ?: true
                    Log.d("SyncManager", "Remote config fetched successfully: maxSubscribed=${preferenceManager.maxActiveItemsSubscribed}, maxFree=${preferenceManager.maxActiveItemsFree}, assistantChatEnabled=${preferenceManager.assistantChatEnabled}")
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
                if (preferenceManager.userPostalCode.isNotBlank()) {
                    firestoreRepository.updateUserPostalCode(preferenceManager.userPostalCode)
                }
                Log.d("SyncManager", "User location and language synced to Firestore.")
            } catch (e: Exception) {
                Log.e("SyncManager", "Failed to sync user location to Firestore", e)
            }
        }
    }

    /**
     * Logs a savings event to the Insights history ledger the first time we
     * see [cloudItem]'s tracked retailer price sit below what the user paid.
     * Only counts a same-merchant drop on an item that's still returnable --
     * mirrors the "actionable" gate used for the hero savings banner in
     * TaskDetailViewCard, so this ledger only ever counts drops that were
     * genuinely worth something to the user at the time.
     *
     * Dedup is DB-backed (compares against the last logged price for this
     * item) rather than diffed against the pre-sync local state, so it's
     * safe to call unconditionally on every sync tick.
     */
    private suspend fun maybeLogPriceDropSavings(cloudItem: ReceiptItem) {
        if (cloudItem.isReturned || !cloudItem.isWithinReturnWindow) return
        val itemIdLong = cloudItem.id.toLongOrNull() ?: return
        val bestListing = cloudItem.marketListings.firstOrNull { it.price > 0 } ?: return
        if (!isSameMerchant(bestListing.seller, cloudItem.merchantName)) return

        val originalPrice = cloudItem.unitPrice
        if (originalPrice <= 0.0 || bestListing.price >= originalPrice) return
        val amountSaved = (originalPrice - bestListing.price).coerceAtLeast(0.0)
        if (amountSaved <= 0.0) return

        try {
            val latest = localRepository.getLatestPriceDropSavingsEventForItem(itemIdLong)
            if (latest != null && latest.newPrice == bestListing.price) {
                // Already logged this exact price -- nothing new happened.
                return
            }

            // NOTE: we deliberately do NOT try to dedupe across different itemIds here.
            // A receipt item that gets duplicated/re-matched under a new id (an OCR/AI
            // correction) and a user who genuinely bought two of the same product as
            // separate line items produce an identical signal at this point -- two
            // items, same merchant, same before/after price -- and cloudItem is always
            // "live" right now, so there's no way to tell them apart here. Getting this
            // wrong by skipping a legitimate second item would silently and permanently
            // lose a real savings event, which is worse than an occasional duplicate row.
            // The Insights screen handles the true-duplicate case instead, where it can
            // check whether the *other* item behind a matching event still exists.

            localRepository.logPriceDropSavingsEvent(
                PriceDropSavingsEvent(
                    itemId = itemIdLong,
                    itemName = cloudItem.itemName,
                    merchantName = cloudItem.merchantName,
                    category = cloudItem.category,
                    originalPrice = originalPrice,
                    newPrice = bestListing.price,
                    amountSaved = amountSaved,
                    currency = cloudItem.currency,
                    detectedAt = System.currentTimeMillis()
                )
            )
            Log.i("SyncManager", "Logged price-drop savings event for ${cloudItem.itemName}: $amountSaved saved at ${cloudItem.merchantName}")
        } catch (e: Exception) {
            Log.e("SyncManager", "Failed to log price-drop savings event for ${cloudItem.itemName}", e)
        }
    }

    private fun isSameMerchant(seller: String?, itemMerchantName: String?): Boolean {
        if (seller.isNullOrBlank() || itemMerchantName.isNullOrBlank()) return false
        val s = seller.trim().lowercase()
        val m = itemMerchantName.trim().lowercase()
        return s == m || s.contains(m) || m.contains(s)
    }
}

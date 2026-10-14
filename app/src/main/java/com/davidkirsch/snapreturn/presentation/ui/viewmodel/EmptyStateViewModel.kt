package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.repository.FirestoreRepository
import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.domain.model.PriceDropSavingsEvent
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import com.davidkirsch.snapreturn.domain.usecase.GetUpcomingDeadlinesUseCase
import com.davidkirsch.snapreturn.domain.usecase.UpdateReceiptItemUseCase
import com.davidkirsch.snapreturn.domain.usecase.UpdateReceiptItemsUseCase
import com.davidkirsch.snapreturn.domain.usecase.DeleteReceiptItemUseCase
import com.davidkirsch.snapreturn.domain.usecase.MarkItemAsReturnedUseCase
import com.davidkirsch.snapreturn.presentation.ui.screens.NavigationItem
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import com.davidkirsch.snapreturn.presentation.utils.CalendarSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

import javax.inject.Inject

/**
 * EmptyStateViewModel - ViewModel for managing the empty state screen's state.
 */
@HiltViewModel
class EmptyStateViewModel @Inject constructor(
    private val getUpcomingDeadlinesUseCase: GetUpcomingDeadlinesUseCase,
    private val updateReceiptItemUseCase: UpdateReceiptItemUseCase,
    private val updateReceiptItemsUseCase: UpdateReceiptItemsUseCase,
    private val calendarSync: CalendarSyncManager,
    private val deleteReceiptItemUseCase: DeleteReceiptItemUseCase,
    private val markItemAsReturnedUseCase: MarkItemAsReturnedUseCase,
    private val repository: ReceiptRepository,
    private val firestoreRepository: FirestoreRepository,
    private val receiptParser: com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser,
    private val billingRepository: com.davidkirsch.snapreturn.data.repository.BillingRepository,
    private val storePolicyRepository: com.davidkirsch.snapreturn.data.repository.StorePolicyRepository,
    val cardBenefitRepository: com.davidkirsch.snapreturn.data.repository.CardBenefitRepository,
    val analyticsManager: AnalyticsManager,
    val barcodeManager: BarcodeManager,
    val preferenceManager: com.davidkirsch.snapreturn.data.local.PreferenceManager,
    val rewardedAdManager: com.davidkirsch.snapreturn.presentation.utils.RewardedAdManager
) : ViewModel() {

    val isSubscribed = billingRepository.isSubscribed
    val subscriptionTier = billingRepository.subscriptionTier

    private val _selectedNavigationItem = MutableStateFlow<NavigationItem?>(
        NavigationItem(
            id = "home",
            label = "Home",
            icon = Icons.Default.Home,
            contentDescription = "Home"
        )
    )
    val selectedNavigationItem: StateFlow<NavigationItem?> = _selectedNavigationItem.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedTaskTypeFilter = MutableStateFlow("Returns")
    val selectedTaskTypeFilter: StateFlow<String> = _selectedTaskTypeFilter.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow("All")
    val selectedCategoryFilter: StateFlow<String> = _selectedCategoryFilter.asStateFlow()

    private val _selectedTaskIdForEdit = MutableStateFlow<String?>(null)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedTaskForEdit: StateFlow<ReceiptItem?> = _selectedTaskIdForEdit
        .flatMapLatest { id ->
            if (id == null) flowOf(null)
            else tasks.map { list -> list.find { it.id == id } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedTaskIdForView = MutableStateFlow<String?>(null)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedTaskForView: StateFlow<ReceiptItem?> = _selectedTaskIdForView
        .flatMapLatest { id ->
            if (id == null) flowOf(null)
            else tasks.map { list -> list.find { it.id == id } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedTaskIdForWarranty = MutableStateFlow<String?>(null)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedTaskForWarranty: StateFlow<ReceiptItem?> = _selectedTaskIdForWarranty
        .flatMapLatest { id ->
            if (id == null) flowOf(null)
            else tasks.map { list -> list.find { it.id == id } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _sessionCategories = MutableStateFlow<Set<String>>(emptySet())
    val sessionCategories: StateFlow<Set<String>> = _sessionCategories.asStateFlow()

    private val _autoOpenGallery = MutableStateFlow(false)
    val autoOpenGallery: StateFlow<Boolean> = _autoOpenGallery.asStateFlow()

    private val _isSearchingWarranty = MutableStateFlow(false)
    val isSearchingWarranty: StateFlow<Boolean> = _isSearchingWarranty.asStateFlow()

    private val _showPastItems = MutableStateFlow(false)
    val showPastItems: StateFlow<Boolean> = _showPastItems.asStateFlow()

    private val _priceDropInfo = MutableStateFlow<com.davidkirsch.snapreturn.domain.model.PriceDropInfo?>(null)
    val priceDropInfo: StateFlow<com.davidkirsch.snapreturn.domain.model.PriceDropInfo?> = _priceDropInfo.asStateFlow()

    val isTemporaryPriceTrackingActive: StateFlow<Boolean> = preferenceManager.temporaryPriceTrackingActiveFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.isTemporaryPriceTrackingActive())

    val temporaryPriceTrackingItemName: StateFlow<String?> = preferenceManager.temporaryPriceTrackingActiveFlow
        .map { preferenceManager.temporaryPriceTrackingItemName ?: tasks.value.firstOrNull()?.itemName }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.temporaryPriceTrackingItemName)

    fun getTemporaryPriceTrackingRemainingHours(): Int = preferenceManager.getTemporaryPriceTrackingRemainingHours()

    fun unlockTemporaryPriceTrackingForLatestItem(itemName: String = "", durationDays: Int = 2) {
        val latestItem = tasks.value.firstOrNull()
        val effectiveName = itemName.ifBlank { latestItem?.itemName ?: preferenceManager.temporaryPriceTrackingItemName ?: "Latest Scanned Item" }
        val effectiveItemId = latestItem?.id ?: ""
        val effectiveReceiptId = latestItem?.receiptId ?: ""
        val expiryMs = System.currentTimeMillis() + (durationDays.toLong() * 24 * 60 * 60 * 1000L)

        preferenceManager.unlockTemporaryPriceTracking(
            itemId = effectiveItemId,
            itemName = effectiveName,
            receiptId = effectiveReceiptId,
            durationDays = durationDays
        )

        viewModelScope.launch {
            try {
                firestoreRepository.updateUserTemporaryPriceTracking(expiryMs)
                if (latestItem != null) {
                    val updatedItem = latestItem.copy(
                        priceTrackingActive = true,
                        priceTrackingUntil = expiryMs
                    )
                    updateReceiptItemUseCase.execute(updatedItem)

                    // Instantly trigger price drop check Cloud Function for this specific item,
                    // unless its return window has already closed.
                    if (updatedItem.isWithinReturnWindow) {
                        receiptParser.checkSingleProductPrice(latestItem.receiptId, updatedItem.id)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("EmptyStateViewModel", "Failed to sync temporary price tracking item to Firestore", e)
            }
        }
    }

    private val refreshTrigger = MutableSharedFlow<Unit>(replay = 1).apply { tryEmit(Unit) }

    // Observe tasks from the database (including expired items)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
    val tasks: StateFlow<List<ReceiptItem>> = refreshTrigger
        .flatMapLatest { 
            getUpcomingDeadlinesUseCase.execute(
                currentDate = java.time.LocalDate.now(),
                includeExpired = true,
                includeReturned = true
            ) 
        }
        .debounce(250) // Prevent rapid UI flickers during batch operations
        .distinctUntilChanged() // Only emit if the list actually changed
        .map { items -> 
            // Sort by createdAt ASC for consistent free-tier slot determination (First item is always free)
            items.sortedBy { it.createdAt } 
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeReturnItemsCount: StateFlow<Int> = tasks.map { items ->
        val currentDate = java.time.LocalDate.now()
        items.count { item ->
            !item.isReturned && (item.returnDeadlineDate == null || !item.returnDeadlineDate!!.isBefore(currentDate))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // All logged price-drop savings events, for the Insights screen's
    // weekly/monthly/yearly/lifetime "saved from price drops" stat -- see
    // PriceDropSavingsEvent's doc comment for why this is a real history
    // rather than a snapshot of today's live deals.
    val priceDropSavingsEvents: StateFlow<List<PriceDropSavingsEvent>> = repository.getAllPriceDropSavingsEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _limitReachedEvent = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val limitReachedEvent: SharedFlow<String> = _limitReachedEvent.asSharedFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val maxActiveItemsLimit: StateFlow<Int> = isSubscribed
        .flatMapLatest { subscribed ->
            preferenceManager.maxActiveItemsFlow.map { preferenceManager.getMaxActiveItems(subscribed) }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, preferenceManager.getMaxActiveItems(isSubscribed.value))

    fun getMaxActiveReturnItemsLimit(): Int {
        return maxActiveItemsLimit.value
    }

    /**
     * Checks whether [targetItem] can become active in the returnable section
     * without exceeding the maximum active items limit (10 for subscribed, 1 for free tier).
     */
    fun canActivateItem(targetItem: ReceiptItem): Boolean {
        val maxLimit = getMaxActiveReturnItemsLimit()
        val currentDate = java.time.LocalDate.now()

        val existingItem = tasks.value.find { it.id == targetItem.id }
        val isCurrentlyActive = existingItem != null &&
                !existingItem.isReturned &&
                (existingItem.returnDeadlineDate == null || !existingItem.returnDeadlineDate!!.isBefore(currentDate))

        // If it's ALREADY active, keeping or editing it does not require a new active slot
        if (isCurrentlyActive) return true

        // Check if target item WILL BE active in the returnable section
        val targetWillBeActive = !targetItem.isReturned &&
                (targetItem.returnDeadlineDate == null || !targetItem.returnDeadlineDate!!.isBefore(currentDate))

        // If target will NOT be active, it won't consume an active return slot
        if (!targetWillBeActive) return true

        // Count how many items in tasks are currently active in the returnable section
        val currentActiveCount = tasks.value.count { item ->
            !item.isReturned && (item.returnDeadlineDate == null || !item.returnDeadlineDate!!.isBefore(currentDate))
        }

        // Otherwise, it needs a new active slot. Ensure current active count is below limit.
        return currentActiveCount < maxLimit
    }

    private val attemptedSyncIds = mutableSetOf<String>()
    private val editMutex = Mutex() // Mutex for manual edits only

    init {
        // Initialize billing connection immediately to have sub status ready
        billingRepository.startConnection()

        // Auto-sync items to calendar if permissions are already granted
        tasks
            .debounce(400) // Gate rapid re-emissions from Room during multi-item updates
            .onEach { items ->
                if (calendarSync.hasCalendarPermissions()) {
                    // Items that already have a calendarEventId are recorded in attemptedSyncIds
                    items.forEach { 
                        if (it.calendarEventId != null) {
                            attemptedSyncIds.add(it.id)
                        }
                    }
                    // ONLY sync if the item has a valid return policy (>= 0) and is unreturned
                    val needsSync = items.any { 
                        it.calendarEventId == null && 
                        (it.returnPolicyDays ?: -1) >= 0 && 
                        !it.isReturned &&
                        !attemptedSyncIds.contains(it.id) 
                    }
                    if (needsSync) {
                        android.util.Log.d("EmptyStateViewModel", "Auto-sync triggered by task emission")
                        syncMissingCalendarEvents(showToast = true)
                    }
                }
            }.launchIn(viewModelScope)
    }

    fun updateSelectedNavItem(item: NavigationItem, resetOverlays: Boolean = true) {
        android.util.Log.d("EmptyStateViewModel", "Updating selected nav item to: ${item.id}, resetOverlays: $resetOverlays")
        _selectedNavigationItem.value = item
        // Clear search when switching tabs
        _searchQuery.value = ""
        
        if (resetOverlays) {
            // Reset detail card states
            _selectedTaskIdForEdit.value = null
            _selectedTaskIdForView.value = null
            _selectedTaskIdForWarranty.value = null
        }
    }

    fun updateTaskTypeFilter(filter: String) {
        _selectedTaskTypeFilter.value = filter
    }

    fun updateCategoryFilter(category: String) {
        _selectedCategoryFilter.value = category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleShowPastItems() {
        _showPastItems.value = !_showPastItems.value
    }

    fun triggerAutoOpenGallery() {
        _autoOpenGallery.value = true
    }

    fun resetAutoOpenGallery() {
        _autoOpenGallery.value = false
    }

    fun refreshData() {
        refreshTrigger.tryEmit(Unit)
    }

    /**
     * Re-queries Google Play Billing for the current purchase state. Play only pushes live
     * updates for purchases completed in this process's active billing flow -- it does NOT
     * notify the app of changes that happen elsewhere (a cancellation or plan change made in
     * the Play Store app, a subscription lapsing, a refund). Without re-querying, the app's
     * cached tier can go stale for as long as the process stays alive in the background.
     * Call this whenever the app returns to the foreground so subscription-gated UI reflects
     * reality without the user having to visit Settings (which already does a fuller
     * billingRepository.refreshSubscription() including a Firestore reconciliation) or force-
     * quitting and relaunching.
     */
    fun refreshSubscriptionStatus() {
        billingRepository.startConnection()
    }

    fun addSessionCategory(category: String) {
        _sessionCategories.value = _sessionCategories.value + category.trim()
    }

    fun selectTaskForEdit(task: ReceiptItem?) {
        if (task != null && task.id != _selectedTaskIdForEdit.value) {
            analyticsManager.logItemEditOpened()
        }
        _selectedTaskIdForEdit.value = task?.id
    }

    /**
     * Opens (or, with null, closes) an item's detail card. [source] is only used for
     * analytics: "list", "deep_link", "price_drop" or "shared_link". Re-selecting the item
     * that's already open (e.g. after it's refreshed) isn't counted as a new open.
     */
    fun selectTaskForView(task: ReceiptItem?, source: String = "list") {
        if (task != null && task.id != _selectedTaskIdForView.value) {
            analyticsManager.logItemDetailOpened(source)
        }
        _selectedTaskIdForView.value = task?.id
    }

    suspend fun searchProductsFromLink(link: String, merchant: String, receiptId: String?) =
        receiptParser.searchProductsFromLink(link, merchant, receiptId)

    // A product link shared to the app (Share -> SnapReturn) waiting for the user to pick which
    // item it's for; then the (itemId, link) pair the item's detail screen should search with.
    private val _sharedProductLink = MutableStateFlow<String?>(null)
    val sharedProductLink: StateFlow<String?> = _sharedProductLink
    private val _pendingItemLink = MutableStateFlow<Pair<String, String>?>(null)
    val pendingItemLink: StateFlow<Pair<String, String>?> = _pendingItemLink

    fun onProductLinkShared(text: String) {
        if (Regex("""https?://\S+""").containsMatchIn(text)) _sharedProductLink.value = text
    }

    fun clearSharedProductLink() {
        _sharedProductLink.value = null
    }

    /** The user picked which item the shared link is for: open it and run the link search there. */
    fun assignSharedLinkToItem(task: ReceiptItem) {
        val link = _sharedProductLink.value ?: return
        _sharedProductLink.value = null
        _pendingItemLink.value = task.id to link
        selectTaskForView(task, source = "shared_link")
    }

    fun consumePendingItemLink() {
        _pendingItemLink.value = null
    }

    suspend fun searchProducts(query: String, merchant: String, brand: String?, receiptId: String? = null): List<com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser.ProductSearchResult> {
        return repository.searchProducts(query, merchant, brand, receiptId).getOrDefault(emptyList())
    }

    suspend fun correctAndEnrichItem(itemId: Long, productId: String, stockImageUrl: String?, productTitle: String? = null, productBrand: String? = null): Result<ReceiptItem> {
        val result = repository.correctAndEnrichItem(itemId, productId, stockImageUrl, productTitle, productBrand)
        if (result.isSuccess) {
            val updated = result.getOrNull()
            if (updated != null) {
                // Force warranty lookup and refresh for the newly selected product
                refreshItemWarranty(updated)
                selectTaskForView(updated)

                // Trigger an instant price check for the newly matched product if user is PRO
                // or the item has temporary price tracking enabled (same gating as saveTaskEdits).
                val isProUser = subscriptionTier.value == com.davidkirsch.snapreturn.domain.model.SubscriptionTier.PRO
                val hasTempTracking = updated.priceTrackingActive && updated.priceTrackingUntil != null && updated.priceTrackingUntil > System.currentTimeMillis()
                if ((isProUser || hasTempTracking) && updated.isWithinReturnWindow) {
                    viewModelScope.launch {
                        try {
                            receiptParser.checkSingleProductPrice(updated.receiptId, updated.id)
                        } catch (e: Exception) {
                            android.util.Log.e("EmptyStateViewModel", "Failed to check single product price after re-match", e)
                        }
                    }
                }
            }
        }
        return result
    }

    private fun refreshItemWarranty(task: ReceiptItem) {
        viewModelScope.launch {
            try {
                val detectedBrand = task.brand
                val brandOrMerchant = if (!detectedBrand.isNullOrBlank()) detectedBrand else task.merchantName
                val warranty = receiptParser.findDetailedWarrantyInfo(
                    task.itemName,
                    brandOrMerchant,
                    task.category
                )
                
                val finalBrand = if (task.brand.isNullOrBlank()) warranty.brand else task.brand
                val finalBrandOrMerchant = if (!finalBrand.isNullOrBlank()) finalBrand else task.merchantName

                val mfrMonths = warranty.warranty_months ?: 0
                // Only build/attach a manufacturer-warranty layer when the lookup
                // actually found one. This used to default to a fake 12-month
                // warranty whenever mfrMonths was 0 or unknown (a consumable/grocery
                // item, or an inconclusive lookup), which showed the user a confident
                // "Active" coverage layer with a real -- but fabricated -- expiry
                // date for coverage that doesn't exist.
                val hasMfrWarranty = mfrMonths > 0
                val mfrExpiry = if (hasMfrWarranty) task.purchaseDate.plusMonths(mfrMonths.toLong()) else null

                val primaryLayer = if (hasMfrWarranty) com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                    type = com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED,
                    providerName = warranty.provider_name ?: finalBrandOrMerchant,
                    durationMonths = mfrMonths,
                    startDateString = task.purchaseDateString,
                    expiryDateString = mfrExpiry.toString(),
                    claimPortalUrl = warranty.claim_url,
                    supportPhone = warranty.support_phone,
                    coversAccidental = false,
                    requirements = warranty.requirements.ifEmpty { listOf("Original Receipt", "Serial Number") },
                    claimSteps = warranty.claim_steps.ifEmpty { listOf("Contact manufacturer support", "Provide proof of purchase") },
                    coveredSummary = warranty.covered_summary ?: "Hardware defects, manufacturing flaws, parts & labor.",
                    exclusionsSummary = warranty.exclusions_summary ?: "Accidental drops, liquid damage, misuse."
                ) else null

                val returnLayer = if ((task.returnPolicyDays ?: -1) >= 0 && task.returnDeadlineDateString != null) {
                    com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                        type = com.davidkirsch.snapreturn.domain.model.CoverageType.RETAILER_RETURN,
                        providerName = task.merchantName,
                        durationMonths = 0,
                        startDateString = task.purchaseDateString,
                        expiryDateString = task.returnDeadlineDateString,
                        claimPortalUrl = null,
                        supportPhone = null,
                        coversAccidental = true,
                        requirements = listOf("Original Receipt", "Original Packaging"),
                        claimSteps = listOf("Bring item and receipt to store", "Request full refund or exchange")
                    )
                } else null

                val existingOtherLayers = task.coverageLayers.filter { 
                    it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED && 
                    it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.RETAILER_RETURN 
                }

                // Re-fetch latest task state from tasks.value or Room repository to preserve concurrent edits (such as priceTrackingUntil or priceTrackingActive)
                val latestTask = tasks.value.find { it.id == task.id } ?: repository.getItemById(task.id.toLongOrNull() ?: -1L) ?: task

                // hasWarranty/warrantyMonths/etc below deliberately reflect ONLY
                // what this fresh lookup found for the newly re-matched product --
                // not whatever warranty data the item happened to carry from before
                // the correction, which described a different product and would be
                // stale (or fabricated, per the old fallback above) for this one.
                val enhancedTask = latestTask.copy(
                    hasWarranty = hasMfrWarranty,
                    brand = finalBrand,
                    warrantyMonths = if (hasMfrWarranty) mfrMonths else 0,
                    warrantyType = if (hasMfrWarranty) warranty.warranty_type else null,
                    warrantyProviderName = if (hasMfrWarranty) (warranty.provider_name ?: finalBrandOrMerchant) else null,
                    claimPortalUrl = if (hasMfrWarranty) warranty.claim_url else null,
                    supportPhone = if (hasMfrWarranty) warranty.support_phone else null,
                    requiredForClaim = if (hasMfrWarranty) warranty.requirements.ifEmpty { listOf("Original Receipt", "Serial Number") } else emptyList(),
                    claimSteps = if (hasMfrWarranty) warranty.claim_steps.ifEmpty { listOf("Contact manufacturer support", "Provide proof of purchase") } else emptyList(),
                    whatIsCovered = if (hasMfrWarranty) (warranty.covered_summary ?: "Hardware defects, manufacturing flaws, parts & labor.") else null,
                    whatIsExcluded = if (hasMfrWarranty) (warranty.exclusions_summary ?: "Accidental drops, liquid damage, misuse.") else null,
                    warrantyExpiryDateString = mfrExpiry?.toString(),
                    coverageLayers = listOfNotNull(returnLayer, primaryLayer) + existingOtherLayers
                )

                updateReceiptItemUseCase.execute(enhancedTask)
                selectTaskForView(enhancedTask)
            } catch (e: Exception) {
                android.util.Log.e("EmptyStateViewModel", "Failed to refresh warranty for re-matched item ${task.itemName}", e)
            }
        }
    }

    fun selectTaskForWarranty(task: ReceiptItem?) {
        if (task != null && task.id != _selectedTaskIdForWarranty.value) {
            analyticsManager.logWarrantyDetailOpened()
        }
        _selectedTaskIdForWarranty.value = task?.id
    }

    fun handlePriceDropNotification(
        receiptId: String,
        itemId: String,
        cheaperPrice: Double,
        merchantName: String,
        shoppingUrl: String,
        listingsJson: String? = null
    ) {
        viewModelScope.launch {
            // 1. Try to find locally first (wait for tasks to load if they are empty)
            withTimeoutOrNull(2000) {
                tasks.filter { it.isNotEmpty() }.first()
            }
            
            // Item ID "0" is often a placeholder. If it's "0", we fallback to matching by receiptId.
            var task = tasks.value.find { 
                it.id == itemId || (itemId == "0" && it.receiptId == receiptId)
            }
            
            // 2. If not found locally, fetch from Firestore
            if (task == null && receiptId.isNotEmpty()) {
                android.util.Log.d("EmptyStateViewModel", "Item $itemId not found locally. Fetching receipt $receiptId from Firestore...")
                
                // Ensure we have a valid user ID. FCM might trigger before Auth is fully initialized.
                var currentUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                if (currentUid == null) {
                    android.util.Log.d("EmptyStateViewModel", "Auth not ready, waiting...")
                    // Wait up to 5 seconds for auth
                    withTimeoutOrNull(5000) {
                        while (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid == null) {
                            kotlinx.coroutines.delay(500)
                        }
                    }
                    currentUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                }

                if (currentUid == null) {
                    android.util.Log.w("EmptyStateViewModel", "Still no authenticated user. Cannot fetch receipt from cloud.")
                    return@launch
                }

                val cloudReceipt = firestoreRepository.getReceiptById(currentUid, receiptId)
                if (cloudReceipt != null) {
                    android.util.Log.d("EmptyStateViewModel", "Cloud receipt found with ${cloudReceipt.items.size} items. Saving locally...")
                    // Save to local database (this will trigger a tasks emission)
                    repository.scanReceipt(cloudReceipt)
                    
                    // Wait for the new emission and find the task again
                    withTimeoutOrNull(4000) {
                        tasks.filter { list -> 
                            list.any { it.receiptId == receiptId } 
                        }.first()
                    }
                    task = tasks.value.find { 
                        it.id == itemId || it.receiptId == receiptId 
                    }
                } else {
                    android.util.Log.w("EmptyStateViewModel", "Receipt $receiptId not found in Firestore for user $currentUid")
                }
            }
            
            if (task != null) {
                android.util.Log.i("EmptyStateViewModel", "Price drop item found: ${task.itemName}. Updating state and persistence.")
                
                // Parse listings from JSON string if available using custom adapter for flexible field names
                val parsedListings = com.davidkirsch.snapreturn.domain.model.PriceDropListing.parseListingsJson(listingsJson)

                // Persist the price drop info to the local database
                val updatedTask = task.copy(
                    lastAlertedPrice = cheaperPrice,
                    lastAlertedMerchant = merchantName,
                    lastAlertedUrl = shoppingUrl,
                    lastAlertedListingsJson = listingsJson,
                    marketListings = parsedListings
                )
                updateReceiptItemUseCase.execute(updatedTask)

                _priceDropInfo.value = com.davidkirsch.snapreturn.domain.model.PriceDropInfo(
                    receiptId = receiptId,
                    itemId = updatedTask.id, 
                    cheaperPrice = cheaperPrice,
                    merchantName = merchantName,
                    shoppingUrl = shoppingUrl,
                    listingsJson = listingsJson
                )
                selectTaskForView(updatedTask, source = "price_drop")
            } else {
                android.util.Log.e("EmptyStateViewModel", "Could not find item $itemId (receipt $receiptId) even after cloud fetch.")
            }
        }
    }

    fun clearPriceDropInfo() {
        _priceDropInfo.value = null
    }

    /**
     * Opens the item referenced by an "Open in SnapReturn" App Link (e.g. tapped
     * from a calendar event). Mirrors [handlePriceDropNotification]'s lookup: try
     * locally first, then fall back to fetching the receipt from Firestore if the
     * item isn't found (e.g. the app's local data was cleared/reinstalled).
     */
    fun openItemFromDeepLink(itemId: String, receiptId: String?) {
        viewModelScope.launch {
            withTimeoutOrNull(2000) {
                tasks.filter { it.isNotEmpty() }.first()
            }

            var task = tasks.value.find { it.id == itemId }

            if (task == null && !receiptId.isNullOrBlank()) {
                android.util.Log.d("EmptyStateViewModel", "Deep-linked item $itemId not found locally. Fetching receipt $receiptId from Firestore...")

                var currentUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                if (currentUid == null) {
                    withTimeoutOrNull(5000) {
                        while (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid == null) {
                            kotlinx.coroutines.delay(500)
                        }
                    }
                    currentUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                }

                if (currentUid != null) {
                    val cloudReceipt = firestoreRepository.getReceiptById(currentUid, receiptId)
                    if (cloudReceipt != null) {
                        repository.scanReceipt(cloudReceipt)
                        withTimeoutOrNull(4000) {
                            tasks.filter { list -> list.any { it.receiptId == receiptId } }.first()
                        }
                        task = tasks.value.find { it.id == itemId || it.receiptId == receiptId }
                    } else {
                        android.util.Log.w("EmptyStateViewModel", "Receipt $receiptId not found in Firestore for user $currentUid")
                    }
                } else {
                    android.util.Log.w("EmptyStateViewModel", "No authenticated user; cannot fetch deep-linked receipt from cloud.")
                }
            }

            if (task != null) {
                android.util.Log.i("EmptyStateViewModel", "Deep link resolved to item: ${task!!.itemName}")
                selectTaskForView(task, source = "deep_link")
            } else {
                android.util.Log.e("EmptyStateViewModel", "Deep link could not resolve item $itemId (receiptId: $receiptId)")
            }
        }
    }

    fun resetItemMatch(task: ReceiptItem) {
        analyticsManager.logItemMatchReset()
        viewModelScope.launch {
            val currentProductId = task.productId
            val updatedBlacklist = if (!currentProductId.isNullOrBlank() && !task.blacklistedProductIds.contains(currentProductId)) {
                task.blacklistedProductIds + currentProductId
            } else {
                task.blacklistedProductIds
            }
            val updatedTask = task.copy(
                productId = null,
                blacklistedProductIds = updatedBlacklist,
                lastAlertedPrice = null,
                lastAlertedMerchant = null,
                lastAlertedUrl = null,
                lastAlertedListingsJson = null,
                marketListings = emptyList()
            )
            updateReceiptItemUseCase.execute(updatedTask)
            _priceDropInfo.value = null
            selectTaskForView(updatedTask)
        }
    }

    fun moveTaskToCategory(task: ReceiptItem, newCategory: String) {
        viewModelScope.launch {
            val updatedTask = task.copy(category = newCategory)
            updateReceiptItemUseCase.execute(updatedTask)
        }
    }

    fun updateTask(task: ReceiptItem): Boolean {
        if (!canActivateItem(task)) {
            val maxLimit = getMaxActiveReturnItemsLimit()
            _limitReachedEvent.tryEmit("Limit Reached: You can only track up to $maxLimit active return ${if (maxLimit == 1) "item" else "items"}.")
            return false
        }
        viewModelScope.launch {
            var updatedTask = task
            if (calendarSync.hasCalendarPermissions() && (task.returnPolicyDays ?: -1) >= 0 && !task.isReturned) {
                val eventId = calendarSync.upsertReturnDeadlineEvent(task)
                if (eventId != null) {
                    updatedTask = task.copy(calendarEventId = eventId)
                    calendarSync.notifyCalendarChanged(showToast = false)
                }
            }
            attemptedSyncIds.add(updatedTask.id)
            updateReceiptItemUseCase.execute(updatedTask)
        }
        return true
    }

    fun updateSerialNumber(taskId: String, serialNumber: String) {
        viewModelScope.launch {
            val task = tasks.value.find { it.id == taskId }
            if (task != null) {
                updateReceiptItemUseCase.execute(task.copy(serialNumber = serialNumber))
            }
        }
    }

    /**
     * Sets (or clears) the credit-card-based coverage layers for [taskId]
     * using real, curated per-network/tier terms instead of a fabricated
     * generic assumption.
     * @param tierKey "NETWORK:TIER" (e.g. "VISA:SIGNATURE"), or null to
     * remove any existing credit-card coverage layers.
     */
    fun toggleCreditCardCoverage(taskId: String, tierKey: String?) {
        viewModelScope.launch {
            val task = tasks.value.find { it.id == taskId } ?: return@launch

            val withoutCardLayers = task.coverageLayers.filter {
                it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.CREDIT_CARD_EXTENDED &&
                it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.CREDIT_CARD_PURCHASE_PROTECTION
            }

            // tierKey is a CardBenefitRepository.CardProgramOption.key, e.g.
            // "ISSUER|CHASE|SAPPHIRE" or "NET|VISA|SIGNATURE" (also accepts
            // the legacy "NETWORK:TIER" shape from older app versions).
            val tierBenefits = tierKey?.let { cardBenefitRepository.getBenefitsForKey(it) }

            val newCardLayers = tierBenefits?.let {
                cardBenefitRepository.buildCoverageLayers(
                    it,
                    task.purchaseDate,
                    task.warrantyMonths.takeIf { m -> m > 0 }
                )
            } ?: emptyList()

            updateReceiptItemUseCase.execute(task.copy(coverageLayers = withoutCardLayers + newCardLayers))
        }
    }

    /**
     * Sets (or clears, with null) which currently-overlapping coverage
     * layer the user wants treated as primary for filing a claim -- e.g.
     * choosing to file through a credit card's purchase protection instead
     * of an active store protection plan. See
     * ReceiptItem.determineActiveCoverage() for how this is applied; it's
     * ignored automatically once that layer is no longer actually active.
     */
    fun setPreferredPrimaryCoverage(taskId: String, type: com.davidkirsch.snapreturn.domain.model.CoverageType?) {
        viewModelScope.launch {
            val task = tasks.value.find { it.id == taskId } ?: return@launch
            updateReceiptItemUseCase.execute(task.copy(preferredPrimaryCoverageType = type?.name))
        }
    }

    fun lookupWarrantyForItem(taskId: String) {
        viewModelScope.launch {
            val task = tasks.value.find { it.id == taskId } ?: return@launch
            analyticsManager.logWarrantyLookup()
            _isSearchingWarranty.value = true
            try {
                val warranty = receiptParser.findDetailedWarrantyInfo(
                    task.itemName,
                    task.brand ?: task.merchantName,
                    task.category
                )
                
                val mfrMonths = warranty.warranty_months ?: 0
                if (mfrMonths > 0) {
                    val latestItem = repository.getItemById(task.id.toLongOrNull() ?: -1L) ?: task
                    val mfrExpiry = latestItem.purchaseDate.plusMonths(mfrMonths.toLong())
                    
                    val primaryLayer = com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                        type = com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED,
                        providerName = warranty.provider_name ?: latestItem.merchantName,
                        durationMonths = mfrMonths,
                        startDateString = latestItem.purchaseDateString,
                        expiryDateString = mfrExpiry.toString(),
                        claimPortalUrl = warranty.claim_url,
                        supportPhone = warranty.support_phone,
                        coversAccidental = false,
                        requirements = warranty.requirements,
                        claimSteps = warranty.claim_steps,
                        coveredSummary = warranty.covered_summary,
                        exclusionsSummary = warranty.exclusions_summary
                    )
                    
                    val updatedTask = latestItem.copy(
                        hasWarranty = true,
                        warrantyMonths = mfrMonths,
                        warrantyProviderName = warranty.provider_name,
                        claimPortalUrl = warranty.claim_url,
                        supportPhone = warranty.support_phone,
                        requiredForClaim = warranty.requirements,
                        claimSteps = warranty.claim_steps,
                        whatIsCovered = warranty.covered_summary,
                        whatIsExcluded = warranty.exclusions_summary,
                        warrantyExpiryDateString = mfrExpiry.toString(),
                        coverageLayers = (latestItem.coverageLayers.filter { it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED }) + primaryLayer
                    )
                    updateReceiptItemUseCase.execute(updatedTask)
                }
            } catch (e: Exception) {
                android.util.Log.e("EmptyStateViewModel", "Failed to lookup warranty for ${task.itemName}", e)
            } finally {
                _isSearchingWarranty.value = false
            }
        }
    }

    /** Called from TaskDetailEditCard's save button. */
    fun saveTaskEdits(task: ReceiptItem): Boolean {
        if (!canActivateItem(task)) {
            val maxLimit = getMaxActiveReturnItemsLimit()
            _limitReachedEvent.tryEmit("Limit Reached: You can only track up to $maxLimit active return ${if (maxLimit == 1) "item" else "items"}.")
            return false
        }
        analyticsManager.logItemEdited()
        viewModelScope.launch {
            val originalTask = tasks.value.find { it.id == task.id }
            val nameChanged = originalTask != null && originalTask.itemName != task.itemName
            
            // 1. OPTIMISTIC UPDATE: Save user's manual changes to Room/Calendar immediately
            editMutex.withLock {
                val eventId = calendarSync.upsertReturnDeadlineEvent(task)
                val merged = if (eventId != null) task.copy(calendarEventId = eventId) else task
                attemptedSyncIds.add(merged.id)
                updateReceiptItemUseCase.execute(merged)
            }

            // Trigger instant price check Cloud Function if user is PRO or item has temporary price tracking enabled
            val isProUser = subscriptionTier.value == com.davidkirsch.snapreturn.domain.model.SubscriptionTier.PRO
            val hasTempTracking = task.priceTrackingActive && task.priceTrackingUntil != null && task.priceTrackingUntil > System.currentTimeMillis()
            if ((isProUser || hasTempTracking) && task.isWithinReturnWindow) {
                launch {
                    try {
                        receiptParser.checkSingleProductPrice(task.receiptId, task.id)
                    } catch (e: Exception) {
                        android.util.Log.e("EmptyStateViewModel", "Failed to check single product price in saveTaskEdits", e)
                    }
                }
            }
            
            // 2. BACKGROUND ENHANCEMENT: If the name changed, fetch new AI info without blocking the UI
            if (nameChanged) {
                launch { // Use a child coroutine so it doesn't block the optimistic update feedback
                    try {
                        var enhancedTask = task
                        
                        // Fetch detailed warranty lookup for the new name. Prefer the
                        // item's own brand over the purchase merchant, same as
                        // refreshItemWarranty/correctAndEnrichItem above -- otherwise a
                        // rename alone flips the lookup (and its cache key) from being
                        // anchored to the manufacturer to being anchored to the retailer.
                        val warranty = receiptParser.findDetailedWarrantyInfo(
                            task.itemName,
                            task.brand ?: task.merchantName,
                            task.category
                        )
                        
                        val mfrMonths = warranty.warranty_months ?: 0
                        if (mfrMonths > 0) {
                            val mfrExpiry = task.purchaseDate.plusMonths(mfrMonths.toLong())
                            
                            val primaryLayer = com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                                type = com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED,
                                providerName = warranty.provider_name ?: task.merchantName,
                                durationMonths = mfrMonths,
                                startDateString = task.purchaseDateString,
                                expiryDateString = mfrExpiry.toString(),
                                claimPortalUrl = warranty.claim_url,
                                supportPhone = warranty.support_phone,
                                coversAccidental = false,
                                requirements = warranty.requirements,
                                claimSteps = warranty.claim_steps,
                                coveredSummary = warranty.covered_summary,
                                exclusionsSummary = warranty.exclusions_summary
                            )

                            val returnLayer = if (task.returnPolicyDays != null && task.returnPolicyDays >= 0 && task.returnDeadlineDateString != null) {
                                com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                                    type = com.davidkirsch.snapreturn.domain.model.CoverageType.RETAILER_RETURN,
                                    providerName = task.merchantName,
                                    durationMonths = 0,
                                    startDateString = task.purchaseDateString,
                                    expiryDateString = task.returnDeadlineDateString,
                                    claimPortalUrl = null,
                                    supportPhone = null,
                                    coversAccidental = true,
                                    requirements = listOf("Original Receipt", "Original Packaging"),
                                    claimSteps = listOf("Bring item and receipt to store", "Request full refund or exchange")
                                )
                            } else null

                            enhancedTask = enhancedTask.copy(
                                hasWarranty = true,
                                warrantyMonths = mfrMonths,
                                warrantyType = warranty.warranty_type,
                                warrantyProviderName = warranty.provider_name,
                                claimPortalUrl = warranty.claim_url,
                                supportPhone = warranty.support_phone,
                                requiredForClaim = warranty.requirements,
                                claimSteps = warranty.claim_steps,
                                whatIsCovered = warranty.covered_summary,
                                whatIsExcluded = warranty.exclusions_summary,
                                warrantyExpiryDateString = mfrExpiry.toString(),
                                coverageLayers = listOfNotNull(returnLayer, primaryLayer)
                            )
                        }

                        // Update merchant favicon based on merchantName
                        val merchantDomain = receiptParser.findMerchantDomain(task.merchantName)
                        val merchantFaviconUrl = merchantDomain?.let { domain ->
                            "https://www.google.com/s2/favicons?domain=$domain&sz=128"
                        }
                        if (merchantFaviconUrl != null) {
                            enhancedTask = enhancedTask.copy(merchantFaviconUrl = merchantFaviconUrl)
                        }

                        // Also re-verify return policy if it wasn't already factual (e.g. found on receipt or manually edited)
                        if (!enhancedTask.factualReturnDate) {
                            val policyResult = receiptParser.findReturnPolicy(task.itemName, task.merchantName, task.category)
                            // Same reasoning as the initial scan: the AI lookup returns no days
                            // rather than an unverifiable guess, so fall back to the curated,
                            // offline store policy list before leaving the item with no date.
                            val localFallback = if (policyResult.returnDays == null) {
                                storePolicyRepository.findPolicyForMerchant(task.merchantName)
                            } else null
                            val returnDays = policyResult.returnDays ?: localFallback?.returnWindowDays
                            val usedLocalFallback = policyResult.returnDays == null && localFallback != null
                            enhancedTask = enhancedTask.copy(
                                returnPolicyDays = returnDays,
                                returnDeadlineDateString = returnDays?.let { task.purchaseDate.plusDays(it.toLong()).toString() },
                                returnPolicySource = if (usedLocalFallback) "local_estimate" else policyResult.policySource,
                                returnPolicySourceUrl = if (policyResult.returnDays != null) policyResult.sourceUrl else null,
                                statutoryRightsSummary = policyResult.statutoryRightsSummary,
                                returnPolicyVerified = policyResult.verified,
                                confidence = if (usedLocalFallback) "estimated" else policyResult.confidence
                            )
                        }
                        
                        // CRITICAL: Re-fetch the latest item state from local repository before saving,
                        // to avoid overwriting fields (like stockImageUrl or price drop info) that were updated 
                        // asynchronously by Firestore sync or Cloud Functions while AI calls were running.
                        val latestItem = repository.getItemById(task.id.toLongOrNull() ?: -1L) ?: task

                        val hasMfrWarranty = mfrMonths > 0
                        val finalTask = latestItem.copy(
                            itemName = task.itemName,
                            hasWarranty = if (hasMfrWarranty) true else latestItem.hasWarranty,
                            warrantyMonths = if (hasMfrWarranty) mfrMonths else latestItem.warrantyMonths,
                            warrantyType = if (hasMfrWarranty) warranty.warranty_type else latestItem.warrantyType,
                            warrantyProviderName = if (hasMfrWarranty) warranty.provider_name else latestItem.warrantyProviderName,
                            claimPortalUrl = if (hasMfrWarranty) warranty.claim_url else latestItem.claimPortalUrl,
                            supportPhone = if (hasMfrWarranty) warranty.support_phone else latestItem.supportPhone,
                            requiredForClaim = if (hasMfrWarranty) warranty.requirements else latestItem.requiredForClaim,
                            claimSteps = if (hasMfrWarranty) warranty.claim_steps else latestItem.claimSteps,
                            whatIsCovered = if (hasMfrWarranty) warranty.covered_summary else latestItem.whatIsCovered,
                            whatIsExcluded = if (hasMfrWarranty) warranty.exclusions_summary else latestItem.whatIsExcluded,
                            warrantyExpiryDateString = if (hasMfrWarranty) task.purchaseDate.plusMonths(mfrMonths.toLong()).toString() else latestItem.warrantyExpiryDateString,
                            coverageLayers = if (enhancedTask.coverageLayers.isNotEmpty()) enhancedTask.coverageLayers else latestItem.coverageLayers,
                            merchantFaviconUrl = enhancedTask.merchantFaviconUrl ?: latestItem.merchantFaviconUrl,
                            returnPolicyDays = if (!latestItem.factualReturnDate) enhancedTask.returnPolicyDays else latestItem.returnPolicyDays,
                            returnDeadlineDateString = if (!latestItem.factualReturnDate) enhancedTask.returnDeadlineDateString else latestItem.returnDeadlineDateString,
                            returnPolicySource = if (!latestItem.factualReturnDate) enhancedTask.returnPolicySource else (latestItem.returnPolicySource ?: "receipt"),
                            returnPolicySourceUrl = if (!latestItem.factualReturnDate) enhancedTask.returnPolicySourceUrl else latestItem.returnPolicySourceUrl,
                            statutoryRightsSummary = enhancedTask.statutoryRightsSummary ?: warranty.statutory_rights_summary ?: latestItem.statutoryRightsSummary,
                            returnPolicyVerified = if (!latestItem.factualReturnDate) enhancedTask.returnPolicyVerified else latestItem.returnPolicyVerified,
                            confidence = if (!latestItem.factualReturnDate) enhancedTask.confidence else latestItem.confidence
                        )

                        updateReceiptItemUseCase.execute(finalTask)
                        
                    } catch (e: Exception) {
                        android.util.Log.e("EmptyStateViewModel", "Error background-fetching info for ${task.itemName}", e)
                    }
                }
            }
        }
        return true
    }

    /** Backfills events for tasks created by the scan flow. Safe to call on every emission. */
    fun syncMissingCalendarEvents(force: Boolean = false, showToast: Boolean = true) {
        val hasPerms = calendarSync.hasCalendarPermissions()
        android.util.Log.d("EmptyStateViewModel", "Sync triggered. Permissions: $hasPerms, isSyncing: ${calendarSync.isSyncInProgress()}")
        
        if (!hasPerms) return

        viewModelScope.launch {
            // Use the Singleton's lock to prevent multiple ViewModels from syncing at once
            calendarSync.withSyncLock {
                try {
                    // Fetch absolute latest unreturned items from repository to avoid stale state
                    val currentItems = repository.getAllUnreturnedItems().first()
                    val toSync = currentItems.filter { 
                        val isMissing = it.calendarEventId == null
                        (it.returnPolicyDays ?: -1) >= 0 && // Only sync real items
                        (isMissing || force) && // Sync if missing OR if force is requested (repair mode)
                        (force || !attemptedSyncIds.contains(it.id)) 
                    }
                    
                    android.util.Log.d("EmptyStateViewModel", "Found ${toSync.size} items to sync out of ${currentItems.size} total unreturned items (force=$force).")
                    
                    if (toSync.isEmpty()) return@withSyncLock

                    // Immediately mark these as attempted
                    toSync.forEach { attemptedSyncIds.add(it.id) }

                    val syncedItems = mutableListOf<ReceiptItem>()
                    for (task in toSync) {
                        // Small delay to ensure DB consistency
                        kotlinx.coroutines.delay(50)
                        val latestItem = repository.getItemById(task.id.toLongOrNull() ?: -1L)
                        if (latestItem != null && latestItem.calendarEventId != null && !force) {
                            continue
                        }

                        android.util.Log.d("EmptyStateViewModel", "Attempting to sync task: ${task.itemName}")
                        val eventId = calendarSync.upsertReturnDeadlineEvent(task)
                        if (eventId != null) {
                            syncedItems.add(task.copy(calendarEventId = eventId))
                        } else {
                            attemptedSyncIds.remove(task.id)
                        }
                    }
                    
                    if (syncedItems.isNotEmpty()) {
                        android.util.Log.d("EmptyStateViewModel", "Sync complete. Batch updating ${syncedItems.size} items in DB.")
                        updateReceiptItemsUseCase.execute(syncedItems)
                        
                        kotlinx.coroutines.delay(300)
                        calendarSync.notifyCalendarChanged(showToast = showToast)
                    } else if (toSync.isNotEmpty() && force) {
                        // Only show error toast if manually forced and nothing happened
                        android.util.Log.e("EmptyStateViewModel", "Sync attempted but 0 events were created.")
                        calendarSync.notifyCalendarChanged(
                            errorMessage = "Could not create calendar events. Please ensure a calendar account is signed in.",
                            showToast = showToast
                        )
                    }
                } catch (e: Exception) {
                    android.util.Log.e("EmptyStateViewModel", "Error during calendar sync", e)
                }
            }
        }
    }

    fun hasCalendarPermissions() = calendarSync.hasCalendarPermissions()

    val calendarSyncEnabled: StateFlow<Boolean> = preferenceManager.calendarSyncEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.calendarSyncEnabled)

    /**
     * Toggles the in-app calendar-sync preference (Settings > Calendar Integration).
     * Turning it off also removes every calendar event SnapReturn has already created, so
     * disabling sync doesn't leave stale, never-updated-again events sitting on the user's
     * calendar. Turning it back on backfills events for any items missing one.
     */
    fun setCalendarSyncEnabled(enabled: Boolean) {
        preferenceManager.calendarSyncEnabled = enabled
        if (enabled) {
            syncMissingCalendarEvents(force = true, showToast = false)
            return
        }

        viewModelScope.launch {
            try {
                val itemsWithEvents = repository.getAllItems().first()
                    .filter { it.calendarEventId != null }

                if (itemsWithEvents.isEmpty()) return@launch

                itemsWithEvents.forEach { item ->
                    calendarSync.deleteReturnDeadlineEvent(item.calendarEventId)
                }
                updateReceiptItemsUseCase.execute(
                    itemsWithEvents.map { it.copy(calendarEventId = null) }
                )
                calendarSync.notifyCalendarChanged(showToast = false)
                android.util.Log.d(
                    "EmptyStateViewModel",
                    "Calendar sync disabled. Removed ${itemsWithEvents.size} existing calendar event(s)."
                )
            } catch (e: Exception) {
                android.util.Log.e("EmptyStateViewModel", "Error cleaning up calendar events after disabling sync", e)
            }
        }
    }

    /**
     * Delete a task and its associated calendar event
     */
    fun deleteTask(task: ReceiptItem) {
        viewModelScope.launch {
            analyticsManager.logItemDeleted()
            deleteReceiptItemUseCase.execute(task)
        }
    }

    /**
     * Mark an item as returned
     */
    fun markAsReturned(task: ReceiptItem) {
        analyticsManager.logItemMarkedReturned()
        viewModelScope.launch {
            val receiptId = task.receiptId.toLongOrNull() ?: 0L
            val itemId = task.id.toLongOrNull() ?: 0L
            
            // Delete calendar event if it exists
            if (task.calendarEventId != null) {
                calendarSync.deleteReturnDeadlineEvent(task.calendarEventId)
            }
            
            markItemAsReturnedUseCase.execute(receiptId, itemId)
        }
    }

    /**
     * Revert a returned item back to active
     */
    fun revertReturnedItem(task: ReceiptItem): Boolean {
        val restoredCategory = if (!task.originalCategory.isNullOrBlank() && task.originalCategory != "Returned Items") {
            task.originalCategory
        } else if (task.category != "Returned Items") {
            task.category
        } else {
            "Other"
        }
        val targetItem = task.copy(
            isReturned = false,
            returnedAt = null,
            category = restoredCategory,
            originalCategory = null
        )
        if (!canActivateItem(targetItem)) {
            val maxLimit = getMaxActiveReturnItemsLimit()
            _limitReachedEvent.tryEmit("Limit Reached: You can only track up to $maxLimit active return ${if (maxLimit == 1) "item" else "items"}.")
            return false
        }
        analyticsManager.logItemReturnReverted()
        viewModelScope.launch {
            val itemId = task.id.toLongOrNull() ?: 0L
            attemptedSyncIds.remove(task.id)
            repository.unmarkItemAsReturned(itemId)
            
            // Immediately sync calendar event for the reverted item
            if (calendarSync.hasCalendarPermissions() && (targetItem.returnPolicyDays ?: -1) >= 0) {
                val eventId = calendarSync.upsertReturnDeadlineEvent(targetItem)
                if (eventId != null) {
                    val updated = targetItem.copy(calendarEventId = eventId)
                    attemptedSyncIds.add(updated.id)
                    updateReceiptItemUseCase.execute(updated)
                    calendarSync.notifyCalendarChanged(showToast = true)
                }
            }
        }
        return true
    }

    fun createManualEntry(
        itemName: String,
        merchantName: String,
        price: Double,
        deadlineDate: java.time.LocalDate,
        category: String
    ): Boolean {
        val tempItem = ReceiptItem(
            id = "0",
            receiptId = "0",
            itemName = itemName,
            description = null,
            quantity = 1,
            unitPrice = price,
            totalPrice = price,
            returnDeadlineDateString = deadlineDate.toString(),
            returnPolicyDays = java.time.temporal.ChronoUnit.DAYS.between(
                java.time.LocalDate.now(),
                deadlineDate
            ).toInt(),
            category = category,
            merchantName = merchantName,
            merchantFaviconUrl = null,
            purchaseDateString = java.time.LocalDate.now().toString(),
            isDeadlineManuallyEdited = true,
            factualReturnDate = true,
            notes = "Added manually"
        )

        if (!canActivateItem(tempItem)) {
            val maxLimit = getMaxActiveReturnItemsLimit()
            _limitReachedEvent.tryEmit("Limit Reached: You can only track up to $maxLimit active return ${if (maxLimit == 1) "item" else "items"}.")
            return false
        }

        viewModelScope.launch {
            analyticsManager.logReceiptManualAdded()
            val merchantDomain = receiptParser.findMerchantDomain(merchantName)
            val faviconUrl = merchantDomain?.let { domain ->
                "https://www.google.com/s2/favicons?domain=$domain&sz=128"
            }

            val receipt = com.davidkirsch.snapreturn.domain.model.Receipt(
                id = "${System.currentTimeMillis()}",
                merchantName = merchantName,
                merchantAddress = null,
                purchaseDateString = java.time.LocalDate.now().toString(),
                totalAmount = price,
                items = emptyList(),
                imageUri = null,
                rawOcrText = "Manual Entry",
                returnPolicy = "Manual Entry",
                merchantFaviconUrl = faviconUrl
            )

            val item = tempItem.copy(receiptId = receipt.id, merchantFaviconUrl = faviconUrl)

            val result = repository.scanReceipt(receipt.copy(items = listOf(item)))
            if (result.isSuccess) {
                val savedReceipt = result.getOrNull()
                savedReceipt?.items?.firstOrNull()?.let { savedItem ->
                    if (calendarSync.hasCalendarPermissions() && (savedItem.returnPolicyDays ?: -1) >= 0) {
                        val eventId = calendarSync.upsertReturnDeadlineEvent(savedItem)
                        if (eventId != null) {
                            val updated = savedItem.copy(calendarEventId = eventId)
                            attemptedSyncIds.add(updated.id)
                            updateReceiptItemUseCase.execute(updated)
                            calendarSync.notifyCalendarChanged(showToast = true)
                        }
                    }
                }
                refreshData()
            }
        }
        return true
    }

    fun createTestWarrantyItem() {
        viewModelScope.launch {
            val today = java.time.LocalDate.now()
            // Setting warranty expiry to exactly 30 days from now to trigger the worker check
            val expiryDate = today.plusDays(30)
            
            val receipt = com.davidkirsch.snapreturn.domain.model.Receipt(
                id = "test_${System.currentTimeMillis()}",
                merchantName = "Test Electronics Store",
                merchantAddress = null,
                purchaseDateString = today.minusMonths(11).toString(), // Purchased 11 months ago
                totalAmount = 499.99,
                items = emptyList(),
                imageUri = null,
                rawOcrText = "Test Warranty",
                returnPolicy = "Test"
            )

            val item = ReceiptItem(
                id = "0",
                receiptId = receipt.id,
                itemName = "Test Headphones (30-day expiry)",
                description = "This item was created for testing warranty reminders.",
                quantity = 1,
                unitPrice = 499.99,
                totalPrice = 499.99,
                returnDeadlineDateString = today.minusDays(1).toString(), // Already expired return policy
                returnPolicyDays = 14,
                category = "Electronics",
                merchantName = receipt.merchantName,
                purchaseDateString = receipt.purchaseDateString,
                hasWarranty = true,
                warrantyMonths = 12,
                warrantyType = "MANUFACTURER",
                warrantyExpiryDateString = expiryDate.toString(),
                notes = "Test item for 30-day warranty reminder."
            )

            val result = repository.scanReceipt(receipt.copy(items = listOf(item)))
            if (result.isSuccess) {
                refreshData()
            }
        }
    }

    fun onScanActionClicked() {
        // Future implementation: navigate to camera/scan screen
    }

    fun handleNavigationClick(navigationItemId: String) {
        when (navigationItemId) {
            "home" -> {}
            "scan" -> onScanActionClicked()
            "stores" -> {}
            "settings" -> {}
        }
    }
}

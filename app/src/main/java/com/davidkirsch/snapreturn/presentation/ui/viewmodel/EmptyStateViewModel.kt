package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.repository.FirestoreRepository
import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import com.davidkirsch.snapreturn.domain.usecase.GetUpcomingDeadlinesUseCase
import com.davidkirsch.snapreturn.domain.usecase.UpdateReceiptItemUseCase
import com.davidkirsch.snapreturn.domain.usecase.DeleteReceiptItemUseCase
import com.davidkirsch.snapreturn.domain.usecase.MarkItemAsReturnedUseCase
import com.davidkirsch.snapreturn.presentation.ui.screens.NavigationItem
import com.davidkirsch.snapreturn.presentation.utils.CalendarSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * EmptyStateViewModel - ViewModel for managing the empty state screen's state.
 */
@HiltViewModel
class EmptyStateViewModel @Inject constructor(
    private val getUpcomingDeadlinesUseCase: GetUpcomingDeadlinesUseCase,
    private val updateReceiptItemUseCase: UpdateReceiptItemUseCase,
    private val calendarSync: CalendarSyncManager,
    private val deleteReceiptItemUseCase: DeleteReceiptItemUseCase,
    private val markItemAsReturnedUseCase: MarkItemAsReturnedUseCase,
    private val repository: ReceiptRepository,
    private val receiptParser: com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser,
    private val billingRepository: com.davidkirsch.snapreturn.data.repository.BillingRepository,
    val barcodeManager: BarcodeManager
) : ViewModel() {

    val isSubscribed = billingRepository.isSubscribed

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

    private val _showPastItems = MutableStateFlow(false)
    val showPastItems: StateFlow<Boolean> = _showPastItems.asStateFlow()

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
        .map { items -> 
            // Sort by createdAt ASC for consistent free-tier slot determination (First item is always free)
            items.sortedBy { it.createdAt } 
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val attemptedSyncIds = mutableSetOf<String>()
    private val syncMutex = Mutex()
    private val _isSyncing = AtomicBoolean(false)
    private var isSyncInProgress: Boolean
        get() = _isSyncing.get()
        set(value) = _isSyncing.set(value)

    init {
        // Initialize billing connection immediately to have sub status ready
        billingRepository.startConnection()

        // Auto-sync items to calendar if permissions are already granted
        tasks
            .debounce(400) // Gate rapid re-emissions from Room during multi-item updates
            .onEach { items ->
                if (calendarSync.hasCalendarPermissions()) {
                    // ONLY sync if the item has a valid return policy (>= 0)
                    // This prevents trying to sync "placeholder" items before they are confirmed
                    val needsSync = items.any { 
                        it.calendarEventId == null && 
                        it.returnPolicyDays >= 0 && 
                        !attemptedSyncIds.contains(it.id) 
                    }
                    if (needsSync) {
                        android.util.Log.d("EmptyStateViewModel", "Auto-sync triggered by task emission")
                        syncMissingCalendarEvents()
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

    fun addSessionCategory(category: String) {
        _sessionCategories.value = _sessionCategories.value + category.trim()
    }

    fun selectTaskForEdit(task: ReceiptItem?) {
        _selectedTaskIdForEdit.value = task?.id
    }

    fun selectTaskForView(task: ReceiptItem?) {
        _selectedTaskIdForView.value = task?.id
    }

    fun selectTaskForWarranty(task: ReceiptItem?) {
        _selectedTaskIdForWarranty.value = task?.id
    }

    fun moveTaskToCategory(task: ReceiptItem, newCategory: String) {
        viewModelScope.launch {
            val updatedTask = task.copy(category = newCategory)
            updateReceiptItemUseCase.execute(updatedTask)
        }
    }

    fun updateTask(task: ReceiptItem) {
        viewModelScope.launch {
            updateReceiptItemUseCase.execute(task)
        }
    }

    fun updateSerialNumber(taskId: String, serialNumber: String) {
        viewModelScope.launch {
            val task = tasks.value.find { it.id == taskId }
            if (task != null) {
                updateReceiptItemUseCase.execute(task.copy(serialNumber = serialNumber))
            }
        }
    }

    fun toggleCreditCardCoverage(taskId: String, hasCoverage: Boolean) {
        viewModelScope.launch {
            val task = tasks.value.find { it.id == taskId } ?: return@launch
            
            val updatedLayers = if (hasCoverage) {
                if (task.coverageLayers.any { it.type == com.davidkirsch.snapreturn.domain.model.CoverageType.CREDIT_CARD_EXTENDED }) {
                    task.coverageLayers
                } else {
                    val primaryMonths = maxOf(task.warrantyMonths, 12)
                    val cardStart = task.purchaseDate.plusMonths(primaryMonths.toLong())
                    val cardLayer = com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                        type = com.davidkirsch.snapreturn.domain.model.CoverageType.CREDIT_CARD_EXTENDED,
                        providerName = "Credit Card Extended Protection",
                        durationMonths = 12,
                        startDateString = cardStart.toString(),
                        expiryDateString = cardStart.plusMonths(12).toString(),
                        coversAccidental = false,
                        requirements = listOf("Itemized Store Receipt", "Monthly Credit Card Statement", "Original Manufacturer Warranty Terms"),
                        claimSteps = listOf("Obtain manufacturer repair/denial estimate", "Export proof of purchase from SnapReturn", "Submit claim via your card issuer portal"),
                        coveredSummary = "Extends original OEM warranty by +1 Year",
                        exclusionsSummary = "Excludes accidental drops, liquid damage, and loss"
                    )
                    task.coverageLayers + cardLayer
                }
            } else {
                task.coverageLayers.filter { 
                    it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.CREDIT_CARD_EXTENDED &&
                    it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.CREDIT_CARD_PURCHASE_PROTECTION
                }
            }
            
            updateReceiptItemUseCase.execute(task.copy(coverageLayers = updatedLayers))
        }
    }

    fun lookupWarrantyForItem(taskId: String) {
        viewModelScope.launch {
            val task = tasks.value.find { it.id == taskId } ?: return@launch
            try {
                val warranty = receiptParser.findDetailedWarrantyInfo(
                    task.itemName,
                    task.brand ?: task.merchantName,
                    task.category
                )
                
                if (warranty.warranty_months > 0) {
                    val mfrExpiry = task.purchaseDate.plusMonths(warranty.warranty_months.toLong())
                    
                    val primaryLayer = com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                        type = com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED,
                        providerName = warranty.provider_name ?: task.merchantName,
                        durationMonths = warranty.warranty_months,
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
                    
                    val updatedTask = task.copy(
                        hasWarranty = true,
                        warrantyMonths = warranty.warranty_months,
                        warrantyProviderName = warranty.provider_name,
                        claimPortalUrl = warranty.claim_url,
                        supportPhone = warranty.support_phone,
                        requiredForClaim = warranty.requirements,
                        claimSteps = warranty.claim_steps,
                        whatIsCovered = warranty.covered_summary,
                        whatIsExcluded = warranty.exclusions_summary,
                        warrantyExpiryDateString = mfrExpiry.toString(),
                        coverageLayers = (task.coverageLayers.filter { it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED }) + primaryLayer
                    )
                    updateReceiptItemUseCase.execute(updatedTask)
                }
            } catch (e: Exception) {
                android.util.Log.e("EmptyStateViewModel", "Failed to lookup warranty for ${task.itemName}", e)
            }
        }
    }

    /** Called from TaskDetailEditCard's save button. */
    fun saveTaskEdits(task: ReceiptItem) {
        viewModelScope.launch {
            val originalTask = tasks.value.find { it.id == task.id }
            val nameChanged = originalTask != null && originalTask.itemName != task.itemName
            
            // 1. OPTIMISTIC UPDATE: Save user's manual changes to Room/Calendar immediately
            syncMutex.withLock {
                val eventId = calendarSync.upsertReturnDeadlineEvent(task)
                val merged = if (eventId != null) task.copy(calendarEventId = eventId) else task
                attemptedSyncIds.add(merged.id)
                updateReceiptItemUseCase.execute(merged)
            }
            
            // 2. BACKGROUND ENHANCEMENT: If the name changed, fetch new AI info without blocking the UI
            if (nameChanged) {
                launch { // Use a child coroutine so it doesn't block the optimistic update feedback
                    try {
                        var enhancedTask = task
                        
                        // Fetch detailed warranty lookup for the new name
                        val warranty = receiptParser.findDetailedWarrantyInfo(
                            task.itemName,
                            task.merchantName,
                            task.category
                        )
                        
                        if (warranty.warranty_months > 0) {
                            val mfrExpiry = task.purchaseDate.plusMonths(warranty.warranty_months.toLong())
                            
                            val primaryLayer = com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                                type = com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED,
                                providerName = warranty.provider_name ?: task.merchantName,
                                durationMonths = warranty.warranty_months,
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

                            val returnLayer = if (task.returnPolicyDays >= 0) {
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
                                warrantyMonths = warranty.warranty_months,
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

                        // Also re-verify return policy if it wasn't manually edited
                        if (!task.isDeadlineManuallyEdited) {
                            val policyResult = receiptParser.findReturnPolicy(task.itemName, task.merchantName)
                            if (policyResult.returnDays > 0) {
                                enhancedTask = enhancedTask.copy(
                                    returnPolicyDays = policyResult.returnDays,
                                    returnDeadlineDateString = task.purchaseDate.plusDays(policyResult.returnDays.toLong()).toString(),
                                    confidence = policyResult.confidence
                                )
                            }
                        }
                        
                        // Update Room again with the AI-enhanced data
                        updateReceiptItemUseCase.execute(enhancedTask)
                        
                    } catch (e: Exception) {
                        android.util.Log.e("EmptyStateViewModel", "Error background-fetching info for ${task.itemName}", e)
                    }
                }
            }
        }
    }

    /** Backfills events for tasks created by the scan flow. Safe to call on every emission. */
    fun syncMissingCalendarEvents(force: Boolean = false) {
        val hasPerms = calendarSync.hasCalendarPermissions()
        android.util.Log.d("EmptyStateViewModel", "Sync triggered. Permissions: $hasPerms, isSyncing: $isSyncInProgress")
        
        if (!hasPerms) return

        // CAS-like check to prevent multiple launches before the coroutine starts
        if (!_isSyncing.compareAndSet(false, true) && !force) {
            android.util.Log.d("EmptyStateViewModel", "Sync already in progress (atomic check), skipping.")
            return
        }

        viewModelScope.launch {
            // Use tryLock to instantly skip if another sync is already in progress
            if (!syncMutex.tryLock()) {
                android.util.Log.d("EmptyStateViewModel", "Sync already in progress (mutex locked), skipping.")
                if (!force) isSyncInProgress = false // Reset atomic flag if we didn't get the lock
                return@launch
            }
            
            try {
                // Ensure atomic flag is set (redundant but safe)
                isSyncInProgress = true
                
                // Fetch absolute latest unreturned items from repository to avoid stale state
                val currentItems = repository.getAllUnreturnedItems().first()
                val toSync = currentItems.filter { 
                    val isMissing = it.calendarEventId == null
                    it.returnPolicyDays >= 0 && // Only sync real items
                    (isMissing || force) && // Sync if missing OR if force is requested (repair mode)
                    (force || !attemptedSyncIds.contains(it.id)) 
                }
                
                android.util.Log.d("EmptyStateViewModel", "Found ${toSync.size} items to sync out of ${currentItems.size} total unreturned items (force=$force).")
                
                if (toSync.isEmpty()) return@launch

                // Immediately mark these as attempted to block any quick re-emissions from Room
                toSync.forEach { attemptedSyncIds.add(it.id) }

                var successCount = 0
                for (task in toSync) {
                    // RE-CHECK: Ensure this specific item wasn't synced by a parallel call or manual edit
                    // while we were processing the list. Small delay to ensure DB consistency.
                    kotlinx.coroutines.delay(100)
                    val latestItem = repository.getItemById(task.id.toLongOrNull() ?: -1L)
                    if (latestItem != null && latestItem.calendarEventId != null) {
                        android.util.Log.d("EmptyStateViewModel", "Skipping task ${task.itemName}, already has event ID: ${latestItem.calendarEventId}")
                        continue
                    }

                    android.util.Log.d("EmptyStateViewModel", "Attempting to sync task: ${task.itemName}")
                    val eventId = calendarSync.upsertReturnDeadlineEvent(task)
                    if (eventId != null) {
                        android.util.Log.d("EmptyStateViewModel", "Successfully synced task ${task.itemName} with event ID: $eventId")
                        // Update the DB here
                        updateReceiptItemUseCase.execute(task.copy(calendarEventId = eventId))
                        successCount++
                    } else {
                        android.util.Log.e("EmptyStateViewModel", "Failed to sync task: ${task.itemName}")
                        attemptedSyncIds.remove(task.id)
                    }
                }
                
                if (successCount > 0) {
                    android.util.Log.d("EmptyStateViewModel", "Sync complete. Total success: $successCount. Showing toast.")
                    // Use a small delay before notifying to ensure DB updates have propagated and UI is ready
                    kotlinx.coroutines.delay(500)
                    calendarSync.notifyCalendarChanged()
                } else if (toSync.isNotEmpty()) {
                    android.util.Log.e("EmptyStateViewModel", "Sync attempted but 0 events were created.")
                    calendarSync.notifyCalendarChanged("Could not create calendar events. Please ensure a calendar account is signed in.")
                }
            } catch (e: Exception) {
                android.util.Log.e("EmptyStateViewModel", "Error during calendar sync", e)
            } finally {
                isSyncInProgress = false
                syncMutex.unlock()
            }
        }
    }

    fun hasCalendarPermissions() = calendarSync.hasCalendarPermissions()

    /**
     * Delete a task and its associated calendar event
     */
    fun deleteTask(task: ReceiptItem) {
        viewModelScope.launch {
            deleteReceiptItemUseCase.execute(task)
        }
    }

    /**
     * Mark an item as returned
     */
    fun markAsReturned(task: ReceiptItem) {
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
    fun revertReturnedItem(task: ReceiptItem) {
        viewModelScope.launch {
            val itemId = task.id.toLongOrNull() ?: 0L
            attemptedSyncIds.remove(task.id)
            repository.unmarkItemAsReturned(itemId)
            // No need to call syncMissingCalendarEvents() here, 
            // the tasks flow observer in init will pick it up after the DB update
        }
    }

    fun createManualEntry(
        itemName: String,
        merchantName: String,
        price: Double,
        deadlineDate: java.time.LocalDate,
        category: String
    ) {
        viewModelScope.launch {
            val receipt = com.davidkirsch.snapreturn.domain.model.Receipt(
                id = "${System.currentTimeMillis()}",
                merchantName = merchantName,
                merchantAddress = null,
                purchaseDateString = java.time.LocalDate.now().toString(),
                totalAmount = price,
                items = emptyList(),
                imageUri = null,
                rawOcrText = "Manual Entry",
                returnPolicy = "Manual Entry"
            )

            val item = ReceiptItem(
                id = "0",
                receiptId = receipt.id,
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
                purchaseDateString = java.time.LocalDate.now().toString(),
                isDeadlineManuallyEdited = true,
                notes = "Added manually"
            )

            val result = repository.scanReceipt(receipt.copy(items = listOf(item)))
            if (result.isSuccess) {
                refreshData()
            }
        }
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

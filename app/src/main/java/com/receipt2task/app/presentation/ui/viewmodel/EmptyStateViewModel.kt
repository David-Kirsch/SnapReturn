package com.receipt2task.app.presentation.ui.viewmodel

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.receipt2task.app.domain.model.ReceiptItem
import com.receipt2task.app.domain.usecase.GetUpcomingDeadlinesUseCase
import com.receipt2task.app.domain.usecase.UpdateReceiptItemUseCase
import com.receipt2task.app.domain.usecase.DeleteReceiptItemUseCase
import com.receipt2task.app.presentation.ui.screens.NavigationItem
import com.receipt2task.app.presentation.utils.CalendarSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * EmptyStateViewModel - ViewModel for managing the empty state screen's state.
 */
@HiltViewModel
class EmptyStateViewModel @Inject constructor(
    private val getUpcomingDeadlinesUseCase: GetUpcomingDeadlinesUseCase,
    private val updateReceiptItemUseCase: UpdateReceiptItemUseCase,
    private val calendarSync: CalendarSyncManager,
    private val deleteReceiptItemUseCase: DeleteReceiptItemUseCase
) : ViewModel() {

    private val _selectedNavigationItem = MutableStateFlow<NavigationItem?>(
        NavigationItem(
            id = "home",
            label = "Home",
            icon = Icons.Default.Home,
            contentDescription = "Home"
        )
    )
    val selectedNavigationItem: StateFlow<NavigationItem?> = _selectedNavigationItem.asStateFlow()

    private val _selectedTaskForEdit = MutableStateFlow<ReceiptItem?>(null)
    val selectedTaskForEdit: StateFlow<ReceiptItem?> = _selectedTaskForEdit.asStateFlow()

    private val refreshTrigger = MutableSharedFlow<Unit>(replay = 1).apply { tryEmit(Unit) }

    // Observe tasks from the database
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val tasks: StateFlow<List<ReceiptItem>> = refreshTrigger
        .flatMapLatest { 
            getUpcomingDeadlinesUseCase.execute(java.time.LocalDate.now()) 
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /** Ids we've already attempted this session, so re-emissions don't re-run the sync. */
    private val attemptedSyncIds = mutableSetOf<String>()

    fun updateSelectedNavItem(item: NavigationItem) {
        android.util.Log.d("EmptyStateViewModel", "Updating selected nav item to: ${item.id}")
        _selectedNavigationItem.value = item
    }

    fun refreshData() {
        refreshTrigger.tryEmit(Unit)
    }

    fun selectTaskForEdit(task: ReceiptItem?) {
        _selectedTaskForEdit.value = task
    }

    fun updateTask(task: ReceiptItem) {
        viewModelScope.launch {
            updateReceiptItemUseCase.execute(task)
        }
    }

    /** Called from TaskDetailEditCard's save button. */
    fun saveTaskEdits(task: ReceiptItem) {
        viewModelScope.launch {
            val eventId = calendarSync.upsertReturnDeadlineEvent(task)
            val merged = if (eventId != null) task.copy(calendarEventId = eventId) else task
            attemptedSyncIds += merged.id.toString()
            updateReceiptItemUseCase?.execute(merged)   // single write
        }
    }

    /** Backfills events for tasks created by the scan flow. Safe to call on every emission. */
    fun syncMissingCalendarEvents() {
        if (!calendarSync.hasCalendarPermissions()) return
        viewModelScope.launch {
            val synced = tasks.value
                .filter { it.calendarEventId == null && attemptedSyncIds.add(it.id.toString()) }
                .mapNotNull { task ->
                    val eventId = calendarSync.upsertReturnDeadlineEvent(task)
                    if (eventId != null) {
                        updateReceiptItemUseCase?.execute(task.copy(calendarEventId = eventId))
                        true
                    } else {
                        null
                    }
                }
            
            // Notify calendar apps if we created any events
            if (synced.isNotEmpty()) {
                calendarSync.notifyCalendarChanged()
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

    fun onScanActionClicked() {
        // Future implementation: navigate to camera/scan screen
    }

    fun handleNavigationClick(navigationItemId: String) {
        when (navigationItemId) {
            "home" -> {}
            "scan" -> onScanActionClicked()
            "categories" -> {}
            "settings" -> {}
        }
    }
}

package com.receipt2task.app.presentation.ui.viewmodel

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.receipt2task.app.domain.model.ReceiptItem
import com.receipt2task.app.domain.usecase.GetUpcomingDeadlinesUseCase
import com.receipt2task.app.presentation.ui.screens.NavigationItem
import kotlinx.coroutines.flow.*

/**
 * EmptyStateViewModel - ViewModel for managing the empty state screen's state.
 */
class EmptyStateViewModel(
    private val getUpcomingDeadlinesUseCase: GetUpcomingDeadlinesUseCase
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

    // Observe tasks from the database
    val tasks: StateFlow<List<ReceiptItem>> = getUpcomingDeadlinesUseCase.execute()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun updateSelectedNavItem(item: NavigationItem) {
        _selectedNavigationItem.value = item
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

package com.receipt2task.app.presentation.ui.viewmodel

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.lifecycle.ViewModel
import com.receipt2task.app.presentation.ui.screens.NavigationItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * EmptyStateViewModel - ViewModel for managing the empty state screen's state.
 */
class EmptyStateViewModel : ViewModel() {

    private val _selectedNavigationItem = MutableStateFlow<NavigationItem?>(
        NavigationItem(
            id = "home",
            label = "Home",
            icon = Icons.Default.Home,
            contentDescription = "Home"
        )
    )
    val selectedNavigationItem: StateFlow<NavigationItem?> = _selectedNavigationItem.asStateFlow()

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

package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Data class representing a navigation item for the bottom bar.
 */
data class NavigationItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val contentDescription: String
)

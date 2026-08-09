package com.receipt2task.app.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.receipt2task.app.presentation.ui.components.BottomNavigationBar
import com.receipt2task.app.presentation.ui.components.FeatureCard
import com.receipt2task.app.presentation.ui.components.TaskListSection
import com.receipt2task.app.presentation.ui.components.TopNavigationBar
import com.receipt2task.app.presentation.ui.viewmodel.EmptyStateViewModel

/**
 * EmptyStateScreen - The primary onboarding screen displayed when the user first opens the app.
 * Features a neumorphic design with gradient background, feature card with illustration,
 * and navigation elements.
 */
@Composable
fun EmptyStateScreen(
    viewModel: EmptyStateViewModel,
    onScanClick: () -> Unit = {},
    onNavigationItemClick: (NavigationItem) -> Unit = {}
) {
    val selectedNavItem by viewModel.selectedNavigationItem.collectAsState()
    val tasks by viewModel.tasks.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFF4E00),
                        Color(0xFF121858)
                    ),
                    start = androidx.compose.ui.geometry.Offset(0f, 0f),
                    end = androidx.compose.ui.geometry.Offset(
                        Float.POSITIVE_INFINITY,
                        Float.POSITIVE_INFINITY
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            TopNavigationBar()

            // Scrollable Content Area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    // Updated Padding: Add 100.dp to the bottom so list content clears the dock
                    .padding(
                        start = 16.dp,
                        top = 20.dp,
                        end = 16.dp,
                        bottom = 100.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                FeatureCard(onScanClick = onScanClick)
                TaskListSection(tasks = tasks)
            }
        }

        // Overlay Bottom Navigation Bar anchored at the bottom of the Box
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            BottomNavigationBar(
                selectedItem = selectedNavItem,
                onNavigationItemClick = {
                    viewModel.updateSelectedNavItem(it)
                    onNavigationItemClick(it)
                }
            )
        }
    }
}

/**
 * Data class representing a navigation item for the bottom bar.
 */
data class NavigationItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val contentDescription: String
)

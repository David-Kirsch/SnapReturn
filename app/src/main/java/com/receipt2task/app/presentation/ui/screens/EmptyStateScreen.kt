package com.receipt2task.app.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.receipt2task.app.presentation.ui.components.BottomNavigationBar
import com.receipt2task.app.presentation.ui.components.FeatureCard
import com.receipt2task.app.presentation.ui.components.TaskListSection
import com.receipt2task.app.presentation.ui.components.TopNavigationBar
import com.receipt2task.app.presentation.ui.viewmodel.EmptyStateViewModel

/**
 * EmptyStateScreen - The primary onboarding and dashboard screen.
 * Handles top-level bottom tab routing for Home, Scan, Tasks, Categories, and Settings.
 */
@Composable
fun EmptyStateScreen(
    viewModel: EmptyStateViewModel
) {
    val selectedNavItem by viewModel.selectedNavigationItem.collectAsState()
    val tasks by viewModel.tasks.collectAsState()

    val currentTab = selectedNavItem?.id ?: "home"

    val scanNavItem = remember {
        NavigationItem(
            id = "scan",
            label = "Scan",
            icon = Icons.Filled.DocumentScanner,
            contentDescription = "Scan"
        )
    }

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
            // Top Navigation Bar stays fixed at top across ALL tabs
            TopNavigationBar()

            // Dynamic Tab Content Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (currentTab) {
                    "home" -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    start = 16.dp,
                                    top = 20.dp,
                                    end = 16.dp,
                                    bottom = 100.dp
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            // Point onScanClick to select the "scan" tab on the ViewModel
                            FeatureCard(
                                onScanClick = {
                                    viewModel.updateSelectedNavItem(scanNavItem)
                                }
                            )
                            TaskListSection(
                                tasks = tasks,
                                limit = 3,
                                onTaskClick = {
                                    viewModel.updateSelectedNavItem(
                                        NavigationItem("tasks", "Tasks", Icons.Default.ListAlt, "Tasks")
                                    )
                                }
                            )
                        }
                    }
                    "scan" -> {
                        ScanScreen(
                            onReceiptScanned = {
                                // Navigate back home after successful scan
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("home", "Home", Icons.Default.Home, "Home")
                                )
                            },
                            onBack = {
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("home", "Home", Icons.Default.Home, "Home")
                                )
                            }
                        )
                    }
                    "tasks" -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    start = 16.dp,
                                    top = 20.dp,
                                    end = 16.dp,
                                    bottom = 100.dp
                                )
                        ) {
                            TaskListSection(tasks = tasks)
                        }
                    }
                    "categories" -> {
                        PlaceholderScreen(
                            title = "Categories",
                            onBack = {
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("home", "Home", Icons.Default.Home, "Home")
                                )
                            }
                        )
                    }
                    "settings" -> {
                        PlaceholderScreen(
                            title = "Settings",
                            onBack = {
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("home", "Home", Icons.Default.Home, "Home")
                                )
                            }
                        )
                    }
                }
            }
        }

        // Bottom Navigation Bar stays fixed over top of the currentTab view
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            BottomNavigationBar(
                selectedItem = selectedNavItem,
                onNavigationItemClick = { item ->
                    viewModel.updateSelectedNavItem(item)
//                    onNavigationItemClick(item)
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
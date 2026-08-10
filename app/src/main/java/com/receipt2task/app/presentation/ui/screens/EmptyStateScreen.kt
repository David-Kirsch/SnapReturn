package com.receipt2task.app.presentation.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import com.receipt2task.app.domain.model.ReceiptItem
import com.receipt2task.app.presentation.ui.components.BottomNavigationBar
import com.receipt2task.app.presentation.ui.components.FeatureCard
import com.receipt2task.app.presentation.ui.components.TaskDetailEditCard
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

    var selectedTaskForEdit by remember { mutableStateOf<ReceiptItem?>(null) }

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
            TopNavigationBar()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (currentTab) {
                    "home", "tasks" -> {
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
                            AnimatedVisibility(
                                visible = selectedTaskForEdit != null,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                selectedTaskForEdit?.let { task ->
                                    TaskDetailEditCard(
                                        task = task,
                                        onSaveTask = { updatedTask ->
                                            viewModel.updateTask(updatedTask)
                                            selectedTaskForEdit = null
                                        },
                                        onClose = {
                                            selectedTaskForEdit = null
                                        }
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = selectedTaskForEdit == null && currentTab == "home",
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                FeatureCard(
                                    onScanClick = {
                                        viewModel.updateSelectedNavItem(scanNavItem)
                                    }
                                )
                            }

                            TaskListSection(
                                tasks = tasks,
                                limit = if (currentTab == "home") 3 else null,
                                onTaskClick = { task ->
                                    selectedTaskForEdit = task
                                }
                            )
                        }
                    }
                    "scan" -> {
                        ScanScreen(
                            onReceiptScanned = {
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

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            BottomNavigationBar(
                selectedItem = selectedNavItem,
                onNavigationItemClick = { item ->
                    viewModel.updateSelectedNavItem(item)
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
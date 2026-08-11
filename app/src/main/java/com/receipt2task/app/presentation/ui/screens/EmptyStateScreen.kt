package com.receipt2task.app.presentation.ui.screens

import android.Manifest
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
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.receipt2task.app.domain.model.ReceiptItem
import com.receipt2task.app.presentation.ui.components.BottomNavigationBar
import com.receipt2task.app.presentation.ui.components.FeatureCard
import com.receipt2task.app.presentation.ui.components.TaskDetailEditCard
import com.receipt2task.app.presentation.ui.components.TaskListSection
import com.receipt2task.app.presentation.ui.components.TopNavigationBar
import com.receipt2task.app.presentation.ui.viewmodel.EmptyStateViewModel

sealed interface PendingCalendarAction {
    data class SaveEdit(val task: ReceiptItem) : PendingCalendarAction
    data object BackfillAll : PendingCalendarAction
}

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
    val context = LocalContext.current

    var selectedTaskForEdit by remember { mutableStateOf<ReceiptItem?>(null) }
    var pendingAction by remember { mutableStateOf<PendingCalendarAction?>(null) }
    var permissionsAsked by rememberSaveable { mutableStateOf(false) }

    val currentTab = selectedNavItem?.id ?: "home"

    val scanNavItem = remember {
        NavigationItem(
            id = "scan",
            label = "Scan",
            icon = Icons.Filled.DocumentScanner,
            contentDescription = "Scan"
        )
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // Grant result doesn't matter here: the ViewModel persists either way,
        // it just skips the calendar leg if permission was denied.
        when (val action = pendingAction) {
            is PendingCalendarAction.SaveEdit -> {
                viewModel.saveTaskEdits(action.task)
                selectedTaskForEdit = null
            }
            PendingCalendarAction.BackfillAll -> viewModel.syncMissingCalendarEvents()
            null -> Unit
        }
        pendingAction = null
    }

    // Calendar events are now created during the save flow in SaveReceiptWithSelectedItemsUseCase
    // This auto-sync is no longer needed and can cause duplicate events
    /*
    LaunchedEffect(tasks) {
        if (tasks.none { it.calendarEventId == null }) return@LaunchedEffect
        if (viewModel.hasCalendarPermissions()) {
            viewModel.syncMissingCalendarEvents()
        } else if (!permissionsAsked) {
            permissionsAsked = true
            pendingAction = PendingCalendarAction.BackfillAll
            calendarPermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            )
        }
    }
    */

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
                                            if (viewModel.hasCalendarPermissions()) {
                                                viewModel.saveTaskEdits(updatedTask)
                                                selectedTaskForEdit = null
                                            } else {
                                                pendingAction = PendingCalendarAction.SaveEdit(updatedTask)
                                                calendarPermissionLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.READ_CALENDAR,
                                                        Manifest.permission.WRITE_CALENDAR
                                                    )
                                                )
                                            }
                                        },
                                        onClose = {
                                            selectedTaskForEdit = null
                                        },
                                        onDelete = {
                                            viewModel.deleteTask(task)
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
                                },
                                onTaskDelete = { task ->
                                    viewModel.deleteTask(task)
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
package com.snapreturn.app.presentation.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.snapreturn.app.domain.model.ReceiptItem
import com.snapreturn.app.presentation.ui.components.BottomNavigationBar
import com.snapreturn.app.presentation.ui.components.DashboardOverviewSection
import com.snapreturn.app.presentation.ui.components.TaskDetailEditCard
import com.snapreturn.app.presentation.ui.components.TaskDetailViewCard
import com.snapreturn.app.presentation.ui.components.TaskListSection
import com.snapreturn.app.presentation.ui.components.TopNavigationBar
import com.snapreturn.app.presentation.ui.viewmodel.EmptyStateViewModel
import com.snapreturn.app.presentation.ui.viewmodel.SearchType
import com.snapreturn.app.presentation.ui.viewmodel.SettingsViewModel
import java.time.LocalDate
import java.time.temporal.ChronoUnit

sealed interface PendingCalendarAction {
    data class SaveEdit(val task: ReceiptItem) : PendingCalendarAction
    data object BackfillAll : PendingCalendarAction
}

/**
 * HomeScreen - Main dashboard for the app.
 * Features top metric overview cards and urgent task activity section.
 */
@Composable
fun HomeScreen(
    viewModel: EmptyStateViewModel,
    settingsViewModel: SettingsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val selectedNavItem by viewModel.selectedNavigationItem.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val selectedTaskForEdit by viewModel.selectedTaskForEdit.collectAsState()
    val selectedTaskForView by viewModel.selectedTaskForView.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchType by viewModel.searchType.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentDate by remember { mutableStateOf(LocalDate.now()) }

    // Refresh today's date when app is resumed
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentDate = LocalDate.now()
                viewModel.refreshData()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var pendingAction by remember { mutableStateOf<PendingCalendarAction?>(null) }
    var permissionsAsked by rememberSaveable { mutableStateOf(false) }

    val currentTab = selectedNavItem?.id ?: "home"
    var showAddCategoryDialog by remember { mutableStateOf(false) }

    val scanNavItem = remember {
        NavigationItem(
            id = "scan",
            label = "Scan",
            icon = Icons.Filled.DocumentScanner,
            contentDescription = "Scan"
        )
    }

    val tasksNavItem = remember {
        NavigationItem(
            id = "tasks",
            label = "Tasks",
            icon = Icons.Default.ListAlt,
            contentDescription = "Tasks"
        )
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            when (val action = pendingAction) {
                is PendingCalendarAction.SaveEdit -> {
                    viewModel.saveTaskEdits(action.task)
                    viewModel.selectTaskForEdit(null)
                }
                PendingCalendarAction.BackfillAll -> viewModel.syncMissingCalendarEvents()
                null -> Unit
            }
        }
        pendingAction = null
    }

    // Notification Permission Launcher (Android 13+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionsAsked = true
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissionsAsked) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF339DA5), // Teal Background Start
                        Color(0xFF287983)  // Teal Background End
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            TopNavigationBar(
                title = when (currentTab) {
                    "categories" -> "Categories"
                    "settings" -> "Settings"
                    "tasks" -> "All Tasks"
                    "scan" -> "Scan"
                    else -> "SnapReturn"
                },
                onBackClick = null,
                onSearchClick = if (currentTab != "tasks") {
                    {
                        viewModel.updateSelectedNavItem(
                            NavigationItem("tasks", "Tasks", Icons.Default.ListAlt, "Tasks")
                        )
                    }
                } else null,
                trailingAction = if (currentTab == "categories") {
                    {
                        IconButton(
                            onClick = { showAddCategoryDialog = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add Category",
                                tint = Color(0xFF1E2022),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else null
            )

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
                                    top = 16.dp,
                                    end = 16.dp,
                                    bottom = 100.dp
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Expandable Task Edit Sheet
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
                                                viewModel.selectTaskForEdit(null)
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
                                            viewModel.selectTaskForEdit(null)
                                        },
                                        barcodeManager = viewModel.barcodeManager
                                    )
                                }
                            }

                            // Expandable Task View Sheet (Read-Only)
                            AnimatedVisibility(
                                visible = selectedTaskForView != null,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                selectedTaskForView?.let { task ->
                                    TaskDetailViewCard(
                                        task = task,
                                        onClose = {
                                            viewModel.selectTaskForView(null)
                                        },
                                        onMarkAsReturned = {
                                            viewModel.markAsReturned(it)
                                            viewModel.selectTaskForView(null)
                                        },
                                        onRevertReturn = {
                                            viewModel.revertReturnedItem(it)
                                            viewModel.selectTaskForView(null)
                                        },
                                        barcodeManager = viewModel.barcodeManager
                                    )
                                }
                            }

                            // Unified Header Section (Dashboard or Search)
                            AnimatedContent(
                                targetState = if (selectedTaskForEdit != null || selectedTaskForView != null) "edit" else currentTab,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(220, delayMillis = 90)) + 
                                     scaleIn(initialScale = 0.92f, animationSpec = tween(220, delayMillis = 90)))
                                    .togetherWith(fadeOut(animationSpec = tween(90)))
                                },
                                label = "HeaderTransition"
                            ) { targetTab ->
                                when (targetTab) {
                                    "home" -> {
                                        val activeTasks = remember(tasks, currentDate) {
                                            tasks.filter { !it.isReturned && !it.returnDeadlineDate.isBefore(currentDate) }
                                        }
                                        val totalActiveCount = activeTasks.size
                                        val urgentTasksCount = activeTasks.count { item ->
                                            val daysUntil = ChronoUnit.DAYS.between(
                                                currentDate,
                                                item.returnDeadlineDate
                                            )
                                            daysUntil <= 3
                                        }
                                        
                                        DashboardOverviewSection(
                                            totalTaskCount = totalActiveCount,
                                            urgentTaskCount = urgentTasksCount,
                                            onScanNewClick = {
                                                viewModel.updateSelectedNavItem(scanNavItem)
                                            }
                                        )
                                    }
                                    "tasks" -> {
                                        SearchSection(
                                            query = searchQuery,
                                            onQueryChange = { viewModel.updateSearchQuery(it) },
                                            searchType = searchType,
                                            onSearchTypeChange = { viewModel.updateSearchType(it) }
                                        )
                                    }
                                    else -> {
                                        // Empty space if editing or on other screens
                                        Spacer(modifier = Modifier.height(0.dp))
                                    }
                                }
                            }

                            // Glassmorphic Card Container for Recent Expenses
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Color(0x80BDE0E2))
                                    .padding(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = if (currentTab == "home") "Last Chance Returns" else "All Items",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F171B)
                                    )

                                    val filteredTasks = remember(tasks, currentTab, currentDate, searchQuery, searchType) {
                                        val baseList = if (currentTab == "home") {
                                            tasks.filter { item ->
                                                !item.isReturned && ChronoUnit.DAYS.between(
                                                    currentDate,
                                                    item.returnDeadlineDate
                                                ) in 0..3
                                            }
                                        } else {
                                            // "All Items" tab - filter out expired ones as they live in Categories
                                            tasks.filter { item -> 
                                                !item.isReturned && !item.returnDeadlineDate.isBefore(currentDate) 
                                            }
                                        }

                                        if (searchQuery.isBlank()) {
                                            baseList
                                        } else {
                                            baseList.filter { item ->
                                                when (searchType) {
                                                    SearchType.ITEM -> item.itemName.contains(searchQuery, ignoreCase = true)
                                                    SearchType.MERCHANT -> item.merchantName.contains(searchQuery, ignoreCase = true)
                                                }
                                            }
                                        }
                                    }

                                    TaskListSection(
                                        tasks = filteredTasks,
                                        limit = null,
                                        currentDate = currentDate,
                                        onTaskClick = { task ->
                                            viewModel.updateSelectedNavItem(tasksNavItem, resetOverlays = false)
                                            viewModel.selectTaskForView(task)
                                            viewModel.selectTaskForEdit(null)
                                        },
                                        onTaskEdit = { task ->
                                            viewModel.updateSelectedNavItem(tasksNavItem, resetOverlays = false)
                                            viewModel.selectTaskForEdit(task)
                                            viewModel.selectTaskForView(null)
                                        },
                                        onTaskDelete = { task ->
                                            viewModel.deleteTask(task)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    "scan" -> {
                        val autoOpenGallery by viewModel.autoOpenGallery.collectAsState()
                        ScanScreen(
                            autoOpenGallery = autoOpenGallery,
                            onGalleryOpened = { viewModel.resetAutoOpenGallery() },
                            onReceiptScanned = {
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("home", "Home", Icons.Default.Home, "Home")
                                )
                                // We no longer need to manually trigger sync here. 
                                // The EmptyStateViewModel observes the database and will 
                                // automatically sync new items as they arrive.
                                if (!viewModel.hasCalendarPermissions()) {
                                    pendingAction = PendingCalendarAction.BackfillAll
                                    calendarPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_CALENDAR,
                                            Manifest.permission.WRITE_CALENDAR
                                        )
                                    )
                                }
                            },
                            onBack = {
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("home", "Home", Icons.Default.Home, "Home")
                                )
                            }
                        )
                    }

                    "categories" -> {
                        CategoriesScreen(
                            viewModel = viewModel,
                            currentDate = currentDate,
                            showAddCategoryDialog = showAddCategoryDialog,
                            onDismissAddCategoryDialog = { showAddCategoryDialog = false },
                            onTaskClick = { task ->
                                viewModel.updateSelectedNavItem(tasksNavItem, resetOverlays = false)
                                viewModel.selectTaskForView(task)
                            },
                            onTaskEdit = { task ->
                                viewModel.updateSelectedNavItem(tasksNavItem, resetOverlays = false)
                                viewModel.selectTaskForEdit(task)
                            }
                        )
                    }

                    "settings" -> {
                        SettingsScreen(
                            viewModel = settingsViewModel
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

@Composable
fun SearchSection(
    query: String,
    onQueryChange: (String) -> Unit,
    searchType: SearchType,
    onSearchTypeChange: (SearchType) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0x80BDE0E2))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = searchType == SearchType.ITEM,
                onClick = { onSearchTypeChange(SearchType.ITEM) },
                label = { Text("Item Name") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFF287983),
                    selectedLabelColor = Color.White
                )
            )
            FilterChip(
                selected = searchType == SearchType.MERCHANT,
                onClick = { onSearchTypeChange(SearchType.MERCHANT) },
                label = { Text("Merchant") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFF287983),
                    selectedLabelColor = Color.White
                )
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search ${if (searchType == SearchType.ITEM) "items" else "merchants"}...") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = Color(0xFF287983)
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear",
                            tint = Color.Gray
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF287983),
                unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                focusedContainerColor = Color.White.copy(alpha = 0.5f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.5f)
            )
        )
    }
}

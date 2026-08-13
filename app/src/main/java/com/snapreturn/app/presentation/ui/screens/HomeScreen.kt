package com.snapreturn.app.presentation.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.snapreturn.app.domain.model.Receipt
import com.snapreturn.app.presentation.ui.components.FinancialImpactCard
import com.snapreturn.app.presentation.ui.components.CategoryPulseSection
import com.snapreturn.app.presentation.ui.components.QuickActionsRow
import androidx.compose.material.icons.filled.CalendarToday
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
    val remindersDaysBefore by settingsViewModel.remindersDaysBefore.collectAsState()
    val priorityHighThreshold by settingsViewModel.priorityHighThreshold.collectAsState()
    val priorityMediumThreshold by settingsViewModel.priorityMediumThreshold.collectAsState()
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
    var showManualEntryDialog by remember { mutableStateOf(false) }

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
                        Color(0xFF1E6068), // Deeper, more sophisticated teal start
                        Color(0xFF0F3D42)  // Deep Forest Teal end
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            TopNavigationBar(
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
                                    (fadeIn(animationSpec = tween(250, delayMillis = 100)) + 
                                     scaleIn(initialScale = 0.95f, animationSpec = tween(250, delayMillis = 100)))
                                    .togetherWith(fadeOut(animationSpec = tween(100)))
                                },
                                label = "HeaderTransition"
                            ) { targetTab ->
                                when (targetTab) {
                                    "home" -> {
                                        val activeTasks = remember(tasks, currentDate) {
                                            tasks.filter { !it.isReturned && !it.returnDeadlineDate.isBefore(currentDate) }
                                        }
                                        val returnedTasks = remember(tasks) {
                                            tasks.filter { it.isReturned }
                                        }
                                        
                                        val daysUntilNext = remember(activeTasks, currentDate) {
                                            activeTasks.map { item ->
                                                ChronoUnit.DAYS.between(currentDate, item.returnDeadlineDate).toInt()
                                            }.minOrNull()
                                        }

                                        val priorityCounts = remember(activeTasks, priorityHighThreshold, priorityMediumThreshold) {
                                            activeTasks.groupBy { item ->
                                                when {
                                                    item.totalPrice >= priorityHighThreshold.toDouble() -> "H"
                                                    item.totalPrice >= priorityMediumThreshold.toDouble() -> "M"
                                                    else -> "L"
                                                }
                                            }.mapValues { it.value.size }
                                        }

                                        val recoveredValue = returnedTasks.sumOf { it.totalPrice }
                                        val activeValue = activeTasks.sumOf { it.totalPrice }
                                        
                                        val categoryCounts = activeTasks.groupBy { it.category }
                                            .mapValues { it.value.size }
                                            .toSortedMap()

                                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                            FinancialImpactCard(
                                                activeValue = activeValue,
                                                recoveredValue = recoveredValue
                                            )
                                            
                                            QuickActionsRow(
                                                onScanClick = {
                                                    viewModel.updateSelectedNavItem(scanNavItem)
                                                },
                                                onManualClick = {
                                                    showManualEntryDialog = true
                                                },
                                                onImportClick = {
                                                    viewModel.updateSelectedNavItem(scanNavItem)
                                                    viewModel.triggerAutoOpenGallery()
                                                }
                                            )

                                            DashboardOverviewSection(
                                                daysUntilNext = daysUntilNext,
                                                priorityCounts = priorityCounts,
                                                remindersDaysBefore = remindersDaysBefore
                                            )

                                            CategoryPulseSection(categoryCounts = categoryCounts)
                                        }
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
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(24.dp))
                                    .padding(20.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text(
                                        text = if (currentTab == "home") "Last Chance Returns" else "All Items",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )

                                    val filteredTasks = remember(tasks, currentTab, currentDate, searchQuery, searchType, remindersDaysBefore) {
                                        val baseList = if (currentTab == "home") {
                                            tasks.filter { item ->
                                                !item.isReturned && ChronoUnit.DAYS.between(
                                                    currentDate,
                                                    item.returnDeadlineDate
                                                ) in 0..remindersDaysBefore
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
                                        remindersDaysBefore = remindersDaysBefore,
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
                            remindersDaysBefore = remindersDaysBefore,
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

    if (showManualEntryDialog) {
        ManualEntryDialog(
            onDismiss = { showManualEntryDialog = false },
            onConfirm = { itemName, merchant, price, deadline, category ->
                viewModel.createManualEntry(itemName, merchant, price, deadline, category)
                showManualEntryDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualEntryDialog(
    onDismiss: () -> Unit,
    onConfirm: (itemName: String, merchant: String, price: Double, deadline: java.time.LocalDate, category: String) -> Unit
) {
    var itemName by remember { mutableStateOf("") }
    var merchant by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Other") }
    var deadline by remember { mutableStateOf(java.time.LocalDate.now().plusDays(30)) }
    var showDatePicker by remember { mutableStateOf(false) }

    val categories = listOf("Clothing", "Electronics", "Jewelry", "Accessories", "Home", "Groceries", "Other")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manual Return Entry", fontWeight = FontWeight.ExtraBold, color = Color(0xFF1E6068)) },
        confirmButton = {
            Button(
                onClick = {
                    if (itemName.isNotBlank() && merchant.isNotBlank()) {
                        onConfirm(itemName, merchant, price.toDoubleOrNull() ?: 0.0, deadline, category)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF339DA5))
            ) {
                Text("Add Item", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.Gray)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = itemName,
                    onValueChange = { itemName = it },
                    label = { Text("Item Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Merchant / Store") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it },
                        label = { Text("Price ($)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    
                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .height(56.dp)
                            .padding(top = 8.dp)
                            .background(Color.Black.copy(alpha = 0.05f), RoundedCornerShape(12.dp))
                            .border(1.dp, Color.Gray.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .clickable { showDatePicker = true }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color(0xFF1E6068)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = deadline.format(java.time.format.DateTimeFormatter.ofPattern("MMM dd")),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1E293B)
                            )
                        }
                    }
                }
                
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat) },
                                onClick = {
                                    category = cat
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = deadline.atStartOfDay(java.time.ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        deadline = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.of("UTC")).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK", fontWeight = FontWeight.Bold, color = Color(0xFF339DA5)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            }
        ) {
            DatePicker(state = datePickerState)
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
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.15f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val chipColors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = Color.White,
                selectedLabelColor = Color(0xFF0F3D42),
                containerColor = Color.White.copy(alpha = 0.15f),
                labelColor = Color.White.copy(alpha = 0.9f)
            )
            
            FilterChip(
                selected = searchType == SearchType.ITEM,
                onClick = { onSearchTypeChange(SearchType.ITEM) },
                label = { Text("Item Name", fontSize = 14.sp) },
                colors = chipColors,
                border = null,
                modifier = Modifier.height(40.dp)
            )
            FilterChip(
                selected = searchType == SearchType.MERCHANT,
                onClick = { onSearchTypeChange(SearchType.MERCHANT) },
                label = { Text("Merchant", fontSize = 14.sp) },
                colors = chipColors,
                border = null,
                modifier = Modifier.height(40.dp)
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search ${if (searchType == SearchType.ITEM) "items" else "merchants"}...", color = Color.White.copy(alpha = 0.6f)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f)
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear",
                            tint = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.White.copy(alpha = 0.5f),
                unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                focusedContainerColor = Color.White.copy(alpha = 0.1f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.1f),
                cursorColor = Color.White,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            )
        )
    }
}

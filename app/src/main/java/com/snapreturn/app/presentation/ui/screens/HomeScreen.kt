package com.snapreturn.app.presentation.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.snapreturn.app.domain.model.ReceiptItem
import com.snapreturn.app.presentation.ui.components.*
import com.snapreturn.app.presentation.ui.viewmodel.EmptyStateViewModel
import com.snapreturn.app.presentation.ui.viewmodel.SettingsViewModel
import com.snapreturn.app.ui.theme.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

sealed interface PendingCalendarAction {
    data class SaveEdit(val task: ReceiptItem) : PendingCalendarAction
    data object BackfillAll : PendingCalendarAction
}

data class StateContainer(
    val editTask: ReceiptItem?,
    val viewTask: ReceiptItem?,
    val warrantyTask: ReceiptItem?,
    val tab: String
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    viewModel: EmptyStateViewModel,
    settingsViewModel: SettingsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val selectedNavItem by viewModel.selectedNavigationItem.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val selectedTaskForEdit by viewModel.selectedTaskForEdit.collectAsState()
    val selectedTaskForView by viewModel.selectedTaskForView.collectAsState()
    val selectedTaskForWarranty by viewModel.selectedTaskForWarranty.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val remindersDaysBefore by settingsViewModel.remindersDaysBefore.collectAsState()
    val priorityHighThreshold by settingsViewModel.priorityHighThreshold.collectAsState()
    val priorityMediumThreshold by settingsViewModel.priorityMediumThreshold.collectAsState()
    val autoOpenGallery by viewModel.autoOpenGallery.collectAsState()
    val showPastItems by viewModel.showPastItems.collectAsState()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentDate by remember { mutableStateOf(LocalDate.now()) }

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

    val returnsCount = remember(tasks, currentDate) {
        tasks.count { !it.isReturned && !it.returnDeadlineDate.isBefore(currentDate) }
    }
    val warrantiesCount = remember(tasks, currentDate) {
        tasks.count {
            val status = it.determineActiveCoverage(currentDate)
            status is com.snapreturn.app.domain.model.CoverageStatus.PrimaryStorePlanActive || 
            status is com.snapreturn.app.domain.model.CoverageStatus.ManufacturerWarrantyActive || 
            status is com.snapreturn.app.domain.model.CoverageStatus.CreditCardExtendedActive
        }
    }
    val archiveCount = remember(tasks, currentDate) {
        tasks.count { it.isReturned || it.returnDeadlineDate.isBefore(currentDate) }
    }

    val currentTab = selectedNavItem?.id ?: "home"
    var showManualEntryDialog by remember { mutableStateOf(false) }

    val scanNavItem = remember {
        NavigationItem("scan", "Scan", Icons.Filled.DocumentScanner, "Scan")
    }
    val tasksNavItem = remember {
        NavigationItem("tasks", "Tasks", Icons.AutoMirrored.Filled.ListAlt, "Tasks")
    }
    val homeNavItem = remember {
        NavigationItem("home", "Home", Icons.Filled.Home, "Home")
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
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

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionsAsked = true }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissionsAsked) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        containerColor = LightCanvas,
        topBar = {
            when {
                selectedTaskForWarranty != null -> {
                    TopNavigationBar(
                        title = "Warranty Passport",
                        onBackClick = { viewModel.selectTaskForWarranty(null) }
                    )
                }
                selectedTaskForView != null -> {
                    TopNavigationBar(
                        title = "Item Details",
                        onBackClick = { viewModel.selectTaskForView(null) }
                    )
                }
                selectedTaskForEdit != null -> {
                    TopNavigationBar(
                        title = "Edit Item",
                        onBackClick = { viewModel.selectTaskForEdit(null) }
                    )
                }
                else -> {
                    TopNavigationBar(
                        title = when (currentTab) {
                            "home" -> null
                            "stores" -> "Store Policies"
                            "tasks" -> "Tracking"
                            "settings" -> "Settings"
                            "scan" -> ""
                            else -> null
                        },
                        onSearchClick = if (currentTab != "tasks" && currentTab != "scan" && currentTab != "stores") {
                        { 
                            viewModel.updateTaskTypeFilter("Returns")
                            viewModel.updateCategoryFilter("All")
                            viewModel.updateSelectedNavItem(tasksNavItem) 
                        }
                    } else null,
                        trailingAction = null
                    )
                }
            }
        },
        bottomBar = {
            BottomNavigationBar(
                selectedItem = selectedNavItem,
                onNavigationItemClick = { 
                    if (it.id == "tasks") {
                        viewModel.updateTaskTypeFilter("Returns")
                        viewModel.updateCategoryFilter("All")
                    }
                    viewModel.updateSelectedNavItem(it) 
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            AnimatedContent(
                targetState = StateContainer(selectedTaskForEdit, selectedTaskForView, selectedTaskForWarranty, currentTab),
                transitionSpec = {
                    (fadeIn(animationSpec = tween(220, delayMillis = 90)) +
                            scaleIn(initialScale = 0.95f, animationSpec = tween(220, delayMillis = 90)))
                        .togetherWith(fadeOut(animationSpec = tween(90)))
                },
                label = "MainContentTransition",
                contentKey = { state ->
                    // Stable key: only trigger animation when switching between modes or items,
                    // not when the content of an item (like serial number) changes.
                    val mode = when {
                        state.warrantyTask != null -> "warranty_${state.warrantyTask.id}"
                        state.editTask != null -> "edit_${state.editTask.id}"
                        state.viewTask != null -> "view_${state.viewTask.id}"
                        else -> "tab_${state.tab}"
                    }
                    mode
                }
            ) { state ->
                val editTask = state.editTask
                val viewTask = state.viewTask
                val warrantyTask = state.warrantyTask
                val tab = state.tab

                when {
                    warrantyTask != null -> {
                        WarrantyDetailScreen(
                            item = warrantyTask,
                            onExportReceipt = {
                                com.snapreturn.app.presentation.utils.ShareHelper.shareProofOfPurchase(context, warrantyTask)
                            },
                            onOpenSupportUrl = { url ->
                                try {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    android.util.Log.e("HomeScreen", "Failed to open support URL", e)
                                }
                            },
                            onCallPhone = { phone ->
                                try {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$phone"))
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    android.util.Log.e("HomeScreen", "Failed to call phone", e)
                                }
                            },
                            onUpdateSerialNumber = { sn ->
                                viewModel.updateSerialNumber(warrantyTask.id, sn)
                                // Update local task in state as well if needed, or just let flow handle it
                            },
                            onToggleCreditCardCoverage = { hasCoverage ->
                                viewModel.toggleCreditCardCoverage(warrantyTask.id, hasCoverage)
                            },
                            onLookupWarranty = {
                                viewModel.lookupWarrantyForItem(warrantyTask.id)
                            }
                        )
                    }
                    editTask != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 150.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            TaskDetailEditCard(
                                task = editTask,
                                onSaveTask = { updatedTask ->
                                    if (viewModel.hasCalendarPermissions()) {
                                        viewModel.saveTaskEdits(updatedTask)
                                        viewModel.selectTaskForEdit(null)
                                    } else {
                                        pendingAction = PendingCalendarAction.SaveEdit(updatedTask)
                                        calendarPermissionLauncher.launch(
                                            arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                                        )
                                    }
                                },
                                barcodeManager = viewModel.barcodeManager
                            )
                        }
                    }
                    viewTask != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 150.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            TaskDetailViewCard(
                                task = viewTask,
                                onMarkAsReturned = {
                                    viewModel.markAsReturned(it)
                                    viewModel.selectTaskForView(null)
                                },
                                onRevertReturn = {
                                    viewModel.revertReturnedItem(it)
                                    viewModel.selectTaskForView(null)
                                },
                                onViewWarranty = {
                                    viewModel.selectTaskForWarranty(it)
                                    viewModel.selectTaskForView(null)
                                },
                                barcodeManager = viewModel.barcodeManager
                            )
                        }
                    }
                    tab == "home" -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            val activeTasks = tasks.filter { !it.isReturned && !it.returnDeadlineDate.isBefore(currentDate) }
                            val returnedTasks = tasks.filter { it.isReturned }

                            if (activeTasks.isNotEmpty()) {
                                ActiveDashboardContent(
                                    tasks = tasks,
                                    currentDate = currentDate,
                                    warrantiesCount = warrantiesCount,
                                    remindersDaysBefore = remindersDaysBefore,
                                    priorityHighThreshold = priorityHighThreshold,
                                    priorityMediumThreshold = priorityMediumThreshold,
                                    onManualClick = { showManualEntryDialog = true },
                                    onImportClick = {
                                        viewModel.updateSelectedNavItem(scanNavItem)
                                        viewModel.triggerAutoOpenGallery()
                                    },
                                    onWarrantiesClick = {
                                        viewModel.updateTaskTypeFilter("Warranties")
                                        viewModel.updateCategoryFilter("All")
                                        viewModel.updateSelectedNavItem(tasksNavItem)
                                    },
                                    onTaskClick = { viewModel.selectTaskForView(it) }
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                                    if (returnedTasks.isNotEmpty()) {
                                        val pendingValue = activeTasks.sumOf { it.totalPrice }
                                        val recoveredValue = returnedTasks.sumOf { it.totalPrice }

                                        FinancialSummaryHero(
                                            pendingValue = pendingValue,
                                            recoveredValue = recoveredValue
                                        )

                                        DashboardQuickActions(
                                            onManualClick = { showManualEntryDialog = true },
                                            onImportClick = {
                                                viewModel.updateSelectedNavItem(scanNavItem)
                                                viewModel.triggerAutoOpenGallery()
                                            }
                                        )
                                    }

                                    EmptyStateContent(
                                        onScanReceiptClick = { viewModel.updateSelectedNavItem(scanNavItem) }
                                    )
                                }
                            }
                        }
                    }
                    tab == "tasks" -> {
                        val selectedCategory by viewModel.selectedCategoryFilter.collectAsState()
                        val selectedTypeFilter by viewModel.selectedTaskTypeFilter.collectAsState()
                        
                        val filteredByTypeTasks = remember(tasks, selectedTypeFilter, currentDate) {
                            tasks.filter {
                                when (selectedTypeFilter) {
                                    "Returns" -> !it.isReturned && !it.returnDeadlineDate.isBefore(currentDate)
                                    "Warranties" -> {
                                        val status = it.determineActiveCoverage(currentDate)
                                        status is com.snapreturn.app.domain.model.CoverageStatus.PrimaryStorePlanActive || 
                                        status is com.snapreturn.app.domain.model.CoverageStatus.ManufacturerWarrantyActive || 
                                        status is com.snapreturn.app.domain.model.CoverageStatus.CreditCardExtendedActive
                                    }
                                    "Archive" -> it.isReturned || it.returnDeadlineDate.isBefore(currentDate)
                                    else -> true
                                }
                            }
                        }

                        val categories = remember(filteredByTypeTasks) {
                            listOf("All") + filteredByTypeTasks.map { it.category }.distinct().sorted()
                        }
                        
                        val filteredTasks = filteredByTypeTasks.filter {
                            val matchesSearch = if (searchQuery.isBlank()) true
                            else it.itemName.contains(searchQuery, ignoreCase = true) ||
                                    it.merchantName.contains(searchQuery, ignoreCase = true)
                            val matchesCategory = if (selectedCategory == "All") true else it.category == selectedCategory
                            matchesSearch && matchesCategory
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(bottom = 96.dp)
                        ) {
                            stickyHeader {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(LightCanvas)
                                        .padding(horizontal = 20.dp)
                                        .padding(top = 16.dp, bottom = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { viewModel.updateSearchQuery(it) },
                                        placeholder = { Text("Search by item or merchant...", color = TextMutedGrey) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        singleLine = true,
                                        leadingIcon = { Icon(Icons.Default.Search, null, tint = DarkTeal) },
                                        trailingIcon = {
                                            if (searchQuery.isNotEmpty()) {
                                                IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                                    Icon(Icons.Default.Close, null, tint = TextMutedGrey)
                                                }
                                            }
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = DarkTeal,
                                            unfocusedBorderColor = Color.Black.copy(alpha = 0.05f),
                                            focusedContainerColor = Color.White,
                                            unfocusedContainerColor = Color.White
                                        )
                                    )

                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        item {
                                            FilterChip(
                                                selected = selectedTypeFilter == "Returns",
                                                onClick = { viewModel.updateTaskTypeFilter("Returns"); viewModel.updateCategoryFilter("All") },
                                                label = { Text("⏱️ Returnable ($returnsCount)") },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = DarkTeal.copy(alpha = 0.1f),
                                                    selectedLabelColor = DarkTeal,
                                                    containerColor = Color.White,
                                                    labelColor = TextMutedGrey
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    borderColor = if (selectedTypeFilter == "Returns") DarkTeal else Color.Black.copy(alpha = 0.05f),
                                                    enabled = true,
                                                    selected = selectedTypeFilter == "Returns",
                                                    borderWidth = 1.dp
                                                ),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                        }

                                        item {
                                            FilterChip(
                                                selected = selectedTypeFilter == "Warranties",
                                                onClick = { viewModel.updateTaskTypeFilter("Warranties"); viewModel.updateCategoryFilter("All") },
                                                label = { Text("🛡️ Warranties ($warrantiesCount)") },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = DarkTeal.copy(alpha = 0.1f),
                                                    selectedLabelColor = DarkTeal,
                                                    containerColor = Color.White,
                                                    labelColor = TextMutedGrey
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    borderColor = if (selectedTypeFilter == "Warranties") DarkTeal else Color.Black.copy(alpha = 0.05f),
                                                    enabled = true,
                                                    selected = selectedTypeFilter == "Warranties",
                                                    borderWidth = 1.dp
                                                ),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                        }

                                        item {
                                            FilterChip(
                                                selected = selectedTypeFilter == "Archive",
                                                onClick = { viewModel.updateTaskTypeFilter("Archive"); viewModel.updateCategoryFilter("All") },
                                                label = { Text("📦 Archive ($archiveCount)") },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = DarkTeal.copy(alpha = 0.1f),
                                                    selectedLabelColor = DarkTeal,
                                                    containerColor = Color.White,
                                                    labelColor = TextMutedGrey
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    borderColor = if (selectedTypeFilter == "Archive") DarkTeal else Color.Black.copy(alpha = 0.05f),
                                                    enabled = true,
                                                    selected = selectedTypeFilter == "Archive",
                                                    borderWidth = 1.dp
                                                ),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                        }
                                    }

                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        items(categories) { category ->
                                            val count = if (category == "All") {
                                                filteredByTypeTasks.size
                                            } else {
                                                filteredByTypeTasks.count { it.category == category }
                                            }
                                            
                                            FilterChip(
                                                selected = selectedCategory == category,
                                                onClick = { viewModel.updateCategoryFilter(category) },
                                                label = { Text("$category ($count)") },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = DarkTeal,
                                                    selectedLabelColor = Color.White,
                                                    containerColor = Color.White,
                                                    labelColor = TextMutedGrey
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    borderColor = if (selectedCategory == category) DarkTeal else Color.Black.copy(alpha = 0.05f),
                                                    enabled = true,
                                                    selected = selectedCategory == category,
                                                    borderWidth = 1.dp
                                                ),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                                    TaskListSection(
                                        tasks = filteredTasks,
                                        currentDate = currentDate,
                                        remindersDaysBefore = remindersDaysBefore,
                                        onTaskClick = { viewModel.selectTaskForView(it) },
                                        onTaskEdit = { viewModel.selectTaskForEdit(it) },
                                        onTaskDelete = { viewModel.deleteTask(it) }
                                    )
                                }
                            }
                        }
                    }
                    tab == "scan" -> {
                        ScanScreen(
                            autoOpenGallery = autoOpenGallery,
                            onGalleryOpened = { viewModel.resetAutoOpenGallery() },
                            onReceiptScanned = { viewModel.updateSelectedNavItem(homeNavItem) },
                            onBack = { viewModel.updateSelectedNavItem(homeNavItem) }
                        )
                    }
                    tab == "stores" -> {
                        StorePoliciesScreen(
                            onScanReceiptForStore = { storeName ->
                                viewModel.updateSelectedNavItem(scanNavItem)
                            }
                        )
                    }
                    tab == "settings" -> {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            emptyStateViewModel = viewModel
                        )
                    }
                    else -> {}
                }
            }
        }
        Spacer(modifier = Modifier.height(50.dp))
    }

    if (showManualEntryDialog) {
        ManualEntryDialog(
            onDismiss = { showManualEntryDialog = false },
            onConfirm = { name, merchant, price, date, cat ->
                viewModel.createManualEntry(name, merchant, price, date, cat)
                showManualEntryDialog = false
            }
        )
    }
}

@Composable
fun ActiveDashboardContent(
    tasks: List<ReceiptItem>,
    currentDate: LocalDate,
    warrantiesCount: Int,
    remindersDaysBefore: Int,
    priorityHighThreshold: Int,
    priorityMediumThreshold: Int,
    onManualClick: () -> Unit,
    onImportClick: () -> Unit,
    onWarrantiesClick: () -> Unit,
    onTaskClick: (ReceiptItem) -> Unit
) {
    val activeTasks = tasks.filter { !it.isReturned && !it.returnDeadlineDate.isBefore(currentDate) }
    val returnedTasks = tasks.filter { it.isReturned }

    val pendingValue = activeTasks.sumOf { it.totalPrice }
    val recoveredValue = returnedTasks.sumOf { it.totalPrice }

    val daysUntilNext = activeTasks.map { ChronoUnit.DAYS.between(currentDate, it.returnDeadlineDate).toInt() }.minOrNull()

    val lastChanceWindow = maxOf(3, remindersDaysBefore)
    val priorityCounts = activeTasks.groupBy {
        when {
            it.totalPrice >= priorityHighThreshold.toDouble() -> "H"
            it.totalPrice >= priorityMediumThreshold.toDouble() -> "M"
            else -> "L"
        }
    }.mapValues { it.value.size }

    FinancialSummaryHero(
        pendingValue = pendingValue,
        recoveredValue = recoveredValue
    )

    DashboardQuickActions(
        onManualClick = onManualClick,
        onImportClick = onImportClick
    )

    if (warrantiesCount > 0) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onWarrantiesClick() },
            shape = RoundedCornerShape(16.dp),
            color = DarkTeal.copy(alpha = 0.05f),
            border = androidx.compose.foundation.BorderStroke(1.dp, DarkTeal.copy(alpha = 0.1f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = DarkTeal.copy(alpha = 0.1f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("🛡️", fontSize = 14.sp)
                        }
                    }
                    Column {
                        Text(
                            text = "$warrantiesCount Active Warranties",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = DarkTeal
                        )
                        Text(
                            text = "Long-term protection organized",
                            fontSize = 11.sp,
                            color = TextMutedGrey
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = null,
                    tint = DarkTeal.copy(alpha = 0.3f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }

    DashboardOverviewSection(
        daysUntilNext = daysUntilNext,
        priorityCounts = priorityCounts,
        remindersDaysBefore = lastChanceWindow
    )

    val categories = activeTasks.groupBy { it.category }.mapValues { it.value.size }.toList().sortedByDescending { it.second }
    if (categories.isNotEmpty()) {
        Column {
            Text("Categories", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextDarkGrey)
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(categories) { (name, count) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.Black.copy(alpha = 0.05f)),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(text = name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextDarkGrey)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "(" + count + ")", fontSize = 13.sp, color = TextMutedGrey)
                        }
                    }
                }
            }
        }
    }

    val lastChance = activeTasks.filter { ChronoUnit.DAYS.between(currentDate, it.returnDeadlineDate) <= lastChanceWindow }
        .sortedBy { it.returnDeadlineDate }

    Column {
        Text(
            text = if (lastChance.isNotEmpty()) "Last Chance Returns" else "Status Update",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = TextDarkGrey
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (lastChance.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                lastChance.forEach { item ->
                    TaskListItem(
                        task = item.toUiModel(currentDate, lastChanceWindow),
                        onTaskClick = { onTaskClick(item) }
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        } else {
            val earliestItem = activeTasks.minByOrNull { it.returnDeadlineDate }
            if (earliestItem != null) {
                val formatter = java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy")
                val deadlineDate = earliestItem.returnDeadlineDate.format(formatter)

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MintAccent.copy(alpha = 0.1f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkTeal.copy(alpha = 0.12f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = MintAccent.copy(alpha = 0.2f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = DarkTeal,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        val statusText = buildAnnotatedString {
                            val bodyStyle = SpanStyle(color = Color(0xFF374151))
                            val highlightStyle = SpanStyle(color = DarkTeal, fontWeight = FontWeight.SemiBold)

                            withStyle(bodyStyle) { append("You’re all set with a ") }
                            withStyle(highlightStyle) { append("comfortable return window") }
                            withStyle(bodyStyle) { append(". We’ll remind you ") }
                            val dayLabel = if (remindersDaysBefore == 1) "day" else "days"
                            withStyle(highlightStyle) { append("$remindersDaysBefore $dayLabel") }
                            withStyle(bodyStyle) { append(" before your return window closes on ") }
                            withStyle(highlightStyle) { append(deadlineDate) }
                            withStyle(bodyStyle) { append(".") }
                        }

                        Text(
                            text = statusText,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardQuickActions(
    onManualClick: () -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = onManualClick,
            modifier = Modifier.weight(1f).height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkTeal),
            border = androidx.compose.foundation.BorderStroke(1.dp, DarkTeal.copy(alpha = 0.2f))
        ) {
            Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Manual", fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = onImportClick,
            modifier = Modifier.weight(1f).height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkTeal),
            border = androidx.compose.foundation.BorderStroke(1.dp, DarkTeal.copy(alpha = 0.2f))
        ) {
            Icon(Icons.Default.FileDownload, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Import", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun FinancialSummaryHero(
    pendingValue: Double,
    recoveredValue: Double,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = DarkTeal),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Pending Returns", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("$" + String.format(Locale.US, "%.2f", pendingValue), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
            Box(modifier = Modifier.width(1.dp).height(40.dp).background(Color.White.copy(alpha = 0.2f)))
            Column(horizontalAlignment = Alignment.End) {
                Text("Money Recovered", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("$" + String.format(Locale.US, "%.2f", recoveredValue), color = MintAccent, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun EmptyStateContent(
    onScanReceiptClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .size(100.dp)
                .background(MintAccent.copy(alpha = 0.2f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(70.dp)
                    .background(DarkTeal, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ReceiptLong,
                    contentDescription = null,
                    tint = MintAccent,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "No Receipts Tracked Yet",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = DarkTeal,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Snap a photo of your latest store receipt. We'll automatically detect items, parse return policies, and set deadline reminders.",
                fontSize = 14.sp,
                color = TextMutedGrey,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.Black.copy(alpha = 0.05f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                GuideStep(icon = "📸", title = "Snap", description = "Capture a paper receipt or upload an e-receipt")
                GuideStep(icon = "⏳", title = "Track", description = "AI extracts items and sets return calendar alerts")
                GuideStep(icon = "💰", title = "Save", description = "Never miss a return deadline or lose money")
            }
        }

        Button(
            onClick = onScanReceiptClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DarkTeal)
        ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Scan Your First Receipt",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun GuideStep(icon: String, title: String, description: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = icon, fontSize = 24.sp)
        Column {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = TextDarkGrey
            )
            Text(
                text = description,
                fontSize = 13.sp,
                color = TextMutedGrey
            )
        }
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
        containerColor = Color.White,
        tonalElevation = 0.dp,
        title = { Text("Manual Return Entry", fontWeight = FontWeight.ExtraBold, color = DarkTeal) },
        confirmButton = {
            Button(
                onClick = {
                    if (itemName.isNotBlank() && merchant.isNotBlank()) {
                        onConfirm(itemName, merchant, price.toDoubleOrNull() ?: 0.0, deadline, category)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = DarkTeal)
            ) {
                Text("Add Item", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMutedGrey)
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
                            .background(LightCanvas, RoundedCornerShape(12.dp))
                            .border(1.dp, DarkTeal.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                            .clickable { showDatePicker = true }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = DarkTeal
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = deadline.format(java.time.format.DateTimeFormatter.ofPattern("MMM dd")),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDarkGrey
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
        val datePickerColors = DatePickerDefaults.colors(
            containerColor = Color.White,
            titleContentColor = DarkTeal,
            headlineContentColor = DarkTeal,
            todayContentColor = DarkTeal,
            todayDateBorderColor = DarkTeal,
            selectedDayContainerColor = DarkTeal,
            selectedDayContentColor = Color.White,
            dayContentColor = TextDarkGrey,
            weekdayContentColor = TextMutedGrey,
            navigationContentColor = DarkTeal
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = datePickerColors,
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        deadline = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.of("UTC")).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK", fontWeight = FontWeight.Bold, color = DarkTeal) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = TextMutedGrey)
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = datePickerColors
            )
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun PreviewEmptyState() {
    SnapReturnTheme {
        Box(modifier = Modifier.background(LightCanvas).padding(20.dp)) {
            EmptyStateContent(onScanReceiptClick = {})
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun PreviewEmptyStateWithReturned() {
    SnapReturnTheme {
        Box(modifier = Modifier.background(LightCanvas).padding(20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                FinancialSummaryHero(pendingValue = 0.0, recoveredValue = 124.50)
                DashboardQuickActions(onManualClick = {}, onImportClick = {})
                EmptyStateContent(onScanReceiptClick = {})
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun PreviewActiveDashboard() {
    SnapReturnTheme {
        Box(modifier = Modifier.background(LightCanvas).padding(20.dp)) {
            ActiveDashboardContent(
                tasks = listOf(
                    com.snapreturn.app.domain.model.ReceiptItem(
                        id = "1",
                        receiptId = "r1",
                        itemName = "MacBook Pro",
                        description = null,
                        quantity = 1,
                        unitPrice = 2499.0,
                        totalPrice = 2499.0,
                        returnDeadlineDate = LocalDate.now().plusDays(5),
                        returnPolicyDays = 14,
                        category = "Electronics",
                        merchantName = "Apple",
                        notes = "Standard return policy applied."
                    )
                ),
                currentDate = LocalDate.now(),
                warrantiesCount = 1,
                remindersDaysBefore = 3,
                priorityHighThreshold = 500,
                priorityMediumThreshold = 100,
                onManualClick = {},
                onImportClick = {},
                onWarrantiesClick = {},
                onTaskClick = {}
            )
        }
    }
}
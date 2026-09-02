package com.davidkirsch.snapreturn.presentation.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.presentation.ui.components.*
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmptyStateViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SettingsViewModel
import com.davidkirsch.snapreturn.presentation.utils.horizontalFadingEdges
import com.davidkirsch.snapreturn.presentation.utils.horizontalScrollbar
import com.davidkirsch.snapreturn.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
    settingsViewModel: SettingsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    wishlistViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.WishlistViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    onNavigateToEmailAuth: () -> Unit = {},
    onNavigateToReportIssue: () -> Unit = {},
    onNavigateToHelpFAQ: () -> Unit = {},
    onLoginSuccess: () -> Unit = {}
) {
    val selectedNavItem by viewModel.selectedNavigationItem.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val selectedTaskForEdit by viewModel.selectedTaskForEdit.collectAsState()
    val selectedTaskForView by viewModel.selectedTaskForView.collectAsState()
    val selectedTaskForWarranty by viewModel.selectedTaskForWarranty.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val remindersDaysBefore by settingsViewModel.remindersDaysBefore.collectAsState()
    val autoOpenGallery by viewModel.autoOpenGallery.collectAsState()
    val isSubscribed by viewModel.isSubscribed.collectAsState()
    val subscriptionTier by viewModel.subscriptionTier.collectAsState()
    val swipeHintShown by settingsViewModel.swipeHintShown.collectAsState()
    val isSearchingWarranty by viewModel.isSearchingWarranty.collectAsState()
    val priceDropInfo by viewModel.priceDropInfo.collectAsState()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentDate by remember { mutableStateOf(LocalDate.now()) }

    // Screen tracking
    LaunchedEffect(selectedNavItem) {
        selectedNavItem?.let {
            viewModel.analyticsManager.logScreenView(it.label)
        }
    }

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
            status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.PrimaryStorePlanActive ||
            status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.ManufacturerWarrantyActive ||
            status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.CreditCardExtendedActive
        }
    }
    val archiveCount = remember(tasks, currentDate) {
        tasks.count { it.isReturned || it.returnDeadlineDate.isBefore(currentDate) }
    }

    val authState by settingsViewModel.authState.collectAsState()
    val isSignedIn = authState is com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState.Authenticated
    val hasStorePolicyAccess = isSignedIn || isSubscribed

    val currentTab = selectedNavItem?.id ?: "home"
    var showManualEntryDialog by remember { mutableStateOf(false) }
    var showLimitPaywall by remember { mutableStateOf(false) }
    var showRegwall by remember { mutableStateOf(false) }

    val scanNavItem = remember {
        NavigationItem("scan", "Scan", Icons.Filled.DocumentScanner, "Scan")
    }
    val tasksNavItem = remember {
        NavigationItem("tasks", "Tasks", Icons.AutoMirrored.Filled.ListAlt, "Tasks")
    }
    val homeNavItem = remember {
        NavigationItem("home", "Home", Icons.Filled.Home, "Home")
    }
    val wishlistNavItem = remember {
        NavigationItem("wishlist", "Wishlist", Icons.Filled.FavoriteBorder, "Wishlist")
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

    // Custom Back Behavior: Always return to Home before exiting
    val isNotOnHome = currentTab != "home"
    val hasOverlayActive = selectedTaskForEdit != null || selectedTaskForView != null || selectedTaskForWarranty != null
    
    // Guarded navigation helper to enforce free tier limits
    val navigateToScan = {
        if (!isSubscribed && tasks.isNotEmpty()) {
            showLimitPaywall = true
        } else {
            viewModel.updateSelectedNavItem(scanNavItem)
        }
    }

    BackHandler(enabled = isNotOnHome || hasOverlayActive) {
        when {
            selectedTaskForWarranty != null -> viewModel.selectTaskForWarranty(null)
            selectedTaskForView != null -> {
                viewModel.selectTaskForView(null)
                viewModel.clearPriceDropInfo()
            }
            selectedTaskForEdit != null -> viewModel.selectTaskForEdit(null)
            currentTab != "home" -> viewModel.updateSelectedNavItem(homeNavItem)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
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
                        onBackClick = { 
                            viewModel.selectTaskForView(null)
                            viewModel.clearPriceDropInfo()
                        }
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
                            "wishlist" -> "Wishlist"
                            "tasks" -> "Tracking"
                            "settings" -> "Settings"
                            "scan" -> ""
                            else -> null
                        },
                        onSearchClick = if (currentTab != "tasks" && currentTab != "scan" && currentTab != "stores" && currentTab != "wishlist") {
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
                    if (it.id == "scan") {
                        navigateToScan()
                    } else {
                        if (it.id == "tasks") {
                            viewModel.updateTaskTypeFilter("Returns")
                            viewModel.updateCategoryFilter("All")
                        }
                        viewModel.updateSelectedNavItem(it) 
                    }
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
                    val mode = when {
                        state.warrantyTask != null -> "warranty_${state.warrantyTask.id}"
                        state.editTask != null -> "edit_${state.editTask.id}"
                        state.viewTask != null -> "view_${state.viewTask.id}"
                        state.tab == "wishlist" -> "wishlist"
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
                                com.davidkirsch.snapreturn.presentation.utils.ShareHelper.shareProofOfPurchase(context, warrantyTask)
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
                                    // Clean up phone number: take the first part before any extra info in parentheses or after delimiters
                                    // e.g. "1-800-SAMSUNG (1-800-726-7864)" -> "1-800-SAMSUNG"
                                    val dialable = if (phone.contains(" (")) {
                                        phone.substringBefore(" (")
                                    } else if (phone.contains("(") && !phone.startsWith("(")) {
                                        phone.substringBefore("(")
                                    } else {
                                        phone
                                    }.trim().substringBefore("/").substringBefore(",")

                                    val intent = android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$dialable"))
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    android.util.Log.e("HomeScreen", "Failed to call phone", e)
                                }
                            },
                            onUpdateSerialNumber = { sn ->
                                viewModel.updateSerialNumber(warrantyTask.id, sn)
                            },
                            onToggleCreditCardCoverage = { hasCoverage ->
                                viewModel.toggleCreditCardCoverage(warrantyTask.id, hasCoverage)
                            },
                            onLookupWarranty = {
                                viewModel.lookupWarrantyForItem(warrantyTask.id)
                            },
                            isSearching = isSearchingWarranty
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
                                priceDropInfo = priceDropInfo,
                                subscriptionTier = subscriptionTier,
                                onMarkAsReturned = {
                                    viewModel.markAsReturned(it)
                                    viewModel.selectTaskForView(null)
                                    viewModel.clearPriceDropInfo()
                                },
                                onRevertReturn = {
                                    viewModel.revertReturnedItem(it)
                                    viewModel.selectTaskForView(null)
                                    viewModel.clearPriceDropInfo()
                                },
                                onViewWarranty = {
                                    viewModel.selectTaskForWarranty(it)
                                    // Removed: viewModel.selectTaskForView(null) 
                                    // Keeping viewTask active so swiping back returns to it.
                                },
                                onResetMatch = {
                                    viewModel.resetItemMatch(it)
                                },
                                barcodeManager = viewModel.barcodeManager
                            )
                        }
                    }
                    tab == "wishlist" -> {
                        WishlistScreen(viewModel = wishlistViewModel)
                    }
                    tab == "stores" -> {
                        StorePoliciesScreen(
                            onScanReceiptForStore = { storeName ->
                                viewModel.updateSelectedNavItem(scanNavItem)
                            },
                            onNavigateToEmailAuth = onNavigateToEmailAuth
                        )
                    }
                    tab == "home" -> {
                        val activeTasks = remember(tasks, currentDate) { tasks.filter { !it.isReturned && !it.returnDeadlineDate.isBefore(currentDate) } }
                        val returnedTasks = remember(tasks) { tasks.filter { it.isReturned } }

                        val lifetimeRecovered = remember(returnedTasks) { returnedTasks.sumOf { it.totalPrice } }
                        val ytdRecovered = remember(returnedTasks, currentDate) {
                            returnedTasks.filter {
                                it.returnedAt?.let { ts ->
                                    val date = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
                                    date.year == currentDate.year
                                } ?: false
                            }.sumOf { it.totalPrice }
                        }
                        val monthlyRecovered = remember(returnedTasks, currentDate) {
                            returnedTasks.filter {
                                it.returnedAt?.let { ts ->
                                    val date = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
                                    date.year == currentDate.year && date.month == currentDate.month
                                } ?: false
                            }.sumOf { it.totalPrice }
                        }

                        if (activeTasks.isEmpty() && returnedTasks.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                // 1. Fixed Header (Sticky)
                                if (!isSubscribed) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.background)
                                            .zIndex(1f)
                                            .padding(horizontal = 20.dp)
                                            .padding(top = 16.dp, bottom = 8.dp)
                                    ) {
                                        FreeTierUsageCard(
                                            trackedItem = tasks.firstOrNull(),
                                            onUpgradeClick = { showLimitPaywall = true },
                                            onScanClick = navigateToScan
                                        )
                                    }
                                }

                                // 2. Scrollable Body
                                val scrollPadding = if (!isSubscribed) 180.dp else 16.dp
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 20.dp)
                                        .padding(top = scrollPadding, bottom = 120.dp),
                                    verticalArrangement = Arrangement.spacedBy(24.dp)
                                ) {
                                    EmptyStateContent(onScanReceiptClick = navigateToScan)
                                }
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxSize()) {
                                // 1. Fixed Header Area
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.background)
                                        .zIndex(1f)
                                        .padding(bottom = 8.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp)
                                            .padding(top = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        val daysUntilNext = activeTasks.minOfOrNull { ChronoUnit.DAYS.between(currentDate, it.returnDeadlineDate).toInt() }

                                        FinancialSummaryHero(
                                            pendingValue = activeTasks.sumOf { it.totalPrice },
                                            lifetimeRecovered = lifetimeRecovered,
                                            ytdRecovered = ytdRecovered,
                                            monthlyRecovered = monthlyRecovered,
                                            daysUntilNext = daysUntilNext,
                                            remindersDaysBefore = maxOf(3, remindersDaysBefore)
                                        )

                                        if (!isSubscribed) {
                                            FreeTierUsageCard(
                                                trackedItem = tasks.firstOrNull(),
                                                onUpgradeClick = { showLimitPaywall = true },
                                                onScanClick = navigateToScan
                                            )
                                        }

//                                        DashboardQuickActions(
//                                            onManualClick = {
//                                                if (!isSubscribed && tasks.isNotEmpty()) {
//                                                    showLimitPaywall = true
//                                                } else {
//                                                    showManualEntryDialog = true
//                                                }
//                                            },
//                                            onImportClick = {
//                                                if (!isSubscribed && tasks.isNotEmpty()) {
//                                                    showLimitPaywall = true
//                                                } else {
//                                                    viewModel.triggerAutoOpenGallery()
//                                                    navigateToScan()
//                                                }
//                                            }
//                                        )

                                        if (warrantiesCount > 0) {
                                            WarrantiesSummaryPill(
                                                count = warrantiesCount,
                                                onClick = {
                                                    viewModel.updateTaskTypeFilter("Warranties")
                                                    viewModel.updateCategoryFilter("All")
                                                    viewModel.updateSelectedNavItem(tasksNavItem)
                                                }
                                            )
                                        }
                                    }
                                }

                                // 2. Scrollable Items
                                val lastChanceWindow = maxOf(3, remindersDaysBefore)
                                val lastChance = activeTasks.filter { ChronoUnit.DAYS.between(currentDate, it.returnDeadlineDate) <= lastChanceWindow }
                                    .sortedBy { it.returnDeadlineDate }

                                var headerPadding = if (warrantiesCount > 0) 330.dp else 270.dp
                                if (!isSubscribed) {
                                    headerPadding += 160.dp // Accommodate FreeTierUsageCard
                                }

                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    // Use contentPadding top to push items below the fixed header
                                    contentPadding = PaddingValues(top = headerPadding, bottom = 120.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    if (activeTasks.isNotEmpty()) {
                                        item {
                                            Text(
                                                text = if (lastChance.isNotEmpty()) "Last Chance Returns" else "Status Update",
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 20.dp)
                                            )
                                        }

                                        if (lastChance.isNotEmpty()) {
                                            itemsIndexed(lastChance) { index, item ->
                                                val isLocked = !isSubscribed && tasks.indexOfFirst { it.id == item.id } > 0
                                                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                                                    TaskListItem(
                                                        task = item.toUiModel(currentDate, lastChanceWindow, isLocked = isLocked, subscriptionTier = subscriptionTier),
                                                        onTaskClick = { 
                                                            if (isLocked) showLimitPaywall = true
                                                            else viewModel.selectTaskForView(item) 
                                                        }
                                                    )
                                                }
                                            }
                                        } else {
                                            item {
                                                val earliestItem = activeTasks.minByOrNull { it.returnDeadlineDate }
                                                if (earliestItem != null) {
                                                    val formatter = java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy")
                                                    val deadlineDate = earliestItem.returnDeadlineDate.format(formatter)
                                                    Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                                                        Card(
                                                            shape = RoundedCornerShape(16.dp),
                                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(20.dp),
                                                                verticalAlignment = Alignment.Top,
                                                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                                                            ) {
                                                                Surface(modifier = Modifier.size(40.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)) {
                                                                    Box(contentAlignment = Alignment.Center) {
                                                                        Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                                                    }
                                                                }
                                                                Text(
                                                                    text = buildAnnotatedString {
                                                                        val bodyStyle = SpanStyle(color = MaterialTheme.colorScheme.onSurface)
                                                                        val highlightStyle = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                                                        withStyle(bodyStyle) { append("You’re all set with a ") }
                                                                        withStyle(highlightStyle) { append("comfortable return window") }
                                                                        withStyle(bodyStyle) { append(". We’ll remind you starting ") }
                                                                        val dayLabel = if (remindersDaysBefore == 1) "day" else "days"
                                                                        withStyle(highlightStyle) { append("$remindersDaysBefore $dayLabel") }
                                                                        withStyle(bodyStyle) { append(" before your return window closes on ") }
                                                                        withStyle(highlightStyle) { append(deadlineDate) }
                                                                        withStyle(bodyStyle) { append(".") }
                                                                    },
                                                                    fontSize = 14.sp,
                                                                    lineHeight = 20.sp
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        // 3. Optional: Store Policy Shortcut (Shown when no active last chance)
                                        if (lastChance.isEmpty()) {
                                            item {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                                                    StorePolicyShortcutCard(
                                                        onClick = { 
                                                            if (hasStorePolicyAccess) {
                                                                viewModel.updateSelectedNavItem(NavigationItem("stores", "Policies", Icons.Default.Storefront, "Policies"))
                                                            } else {
                                                                showRegwall = true
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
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
                                        status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.PrimaryStorePlanActive ||
                                        status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.ManufacturerWarrantyActive ||
                                        status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.CreditCardExtendedActive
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
                                        .background(MaterialTheme.colorScheme.background)
                                        .padding(horizontal = 20.dp)
                                        .padding(top = 16.dp, bottom = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { viewModel.updateSearchQuery(it) },
                                        placeholder = { Text("Search by item or merchant...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        singleLine = true,
                                        leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary) },
                                        trailingIcon = {
                                            if (searchQuery.isNotEmpty()) {
                                                IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                                    Icon(Icons.Default.Close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                                            unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                        )
                                    )

                                    val typeFilterState = rememberLazyListState()
                                    LazyRow(
                                        state = typeFilterState,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .horizontalFadingEdges(typeFilterState, edgeColor = MaterialTheme.colorScheme.background)
                                            .horizontalScrollbar(typeFilterState)
                                    ) {
                                        item {
                                            FilterChip(
                                                selected = selectedTypeFilter == "Returns",
                                                onClick = { viewModel.updateTaskTypeFilter("Returns"); viewModel.updateCategoryFilter("All") },
                                                label = { Text("⏱️ Returnable ($returnsCount)") },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                    containerColor = MaterialTheme.colorScheme.surface,
                                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    borderColor = if (selectedTypeFilter == "Returns") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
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
                                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                    containerColor = MaterialTheme.colorScheme.surface,
                                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    borderColor = if (selectedTypeFilter == "Warranties") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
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
                                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                    containerColor = MaterialTheme.colorScheme.surface,
                                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    borderColor = if (selectedTypeFilter == "Archive") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                                                    enabled = true,
                                                    selected = selectedTypeFilter == "Archive",
                                                    borderWidth = 1.dp
                                                ),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                        }
                                    }

                                    val categoryFilterState = rememberLazyListState()
                                    LazyRow(
                                        state = categoryFilterState,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .horizontalFadingEdges(categoryFilterState, edgeColor = MaterialTheme.colorScheme.background)
                                            .horizontalScrollbar(categoryFilterState)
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
                                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                    selectedLabelColor = if (isSystemInDarkTheme()) Color.Black else Color.White,
                                                    containerColor = MaterialTheme.colorScheme.surface,
                                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    borderColor = if (selectedCategory == category) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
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
                                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                        if (!swipeHintShown && filteredTasks.isNotEmpty()) {
                                            SwipeGuideCard(onDismiss = { settingsViewModel.markSwipeHintShown() })
                                        }
                                        
                                        TaskListSection(
                                            tasks = filteredTasks,
                                            allTasks = tasks,
                                            currentDate = currentDate,
                                            remindersDaysBefore = remindersDaysBefore,
                                            isSubscribed = isSubscribed,
                                            subscriptionTier = subscriptionTier,
                                            showSwipeHint = !swipeHintShown && filteredTasks.isNotEmpty(),
                                            onTaskClick = { viewModel.selectTaskForView(it) },
                                            onTaskEdit = { viewModel.selectTaskForEdit(it) },
                                            onTaskDelete = { viewModel.deleteTask(it) },
                                            onLockedTaskClick = { showLimitPaywall = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    tab == "scan" -> {
                        ScanScreen(
                            autoOpenGallery = autoOpenGallery,
                            onGalleryOpened = { viewModel.resetAutoOpenGallery() },
                            onReceiptScanned = { 
                                // Reset filters and navigate to Tracking (tasks) tab
                                viewModel.updateTaskTypeFilter("Returns")
                                viewModel.updateCategoryFilter("All")
                                viewModel.updateSelectedNavItem(tasksNavItem) 
                            },
                            onBack = { viewModel.updateSelectedNavItem(homeNavItem) },
                            emptyStateViewModel = viewModel
                        )
                    }
                    tab == "settings" -> {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            emptyStateViewModel = viewModel,
                            onNavigateToEmailAuth = onNavigateToEmailAuth,
                            onNavigateToReportIssue = onNavigateToReportIssue,
                            onNavigateToHelpFAQ = onNavigateToHelpFAQ,
                            onNavigateToStorePolicies = {
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("stores", "Store Policies", Icons.Default.Storefront, "Store Policies")
                                )
                            },
                            onLoginSuccess = onLoginSuccess
                        )
                    }
                    else -> {}
                }
            }
        }
        Spacer(modifier = Modifier.height(50.dp))
    }

//    if (showManualEntryDialog) {
//        ManualEntryDialog(
//            onDismiss = { showManualEntryDialog = false },
//            onConfirm = { name, merchant, price, date, cat ->
//                viewModel.createManualEntry(name, merchant, price, date, cat)
//                showManualEntryDialog = false
//            }
//        )
//    }

    if (showRegwall) {
        RegwallBottomSheet(
            onDismiss = { showRegwall = false },
            onCreateAccountClick = {
                showRegwall = false
                onNavigateToEmailAuth()
            },
            onSubscribeClick = {
                showRegwall = false
                showLimitPaywall = true
            }
        )
    }

    if (showLimitPaywall) {
        PaywallBottomSheet(
            onDismiss = { showLimitPaywall = false },
            billingRepository = androidx.hilt.navigation.compose.hiltViewModel<com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel>().billingRepository,
            activity = context as android.app.Activity,
            currentTier = subscriptionTier
        )
    }
}

@Composable
fun StorePolicyShortcutCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("🏪", fontSize = 20.sp)
                }
            }
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Know Before You Buy",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Look up return windows & restocking fees for 100+ major retailers instantly.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
            
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
fun WarrantiesSummaryPill(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("🛡️", fontSize = 14.sp)
                Text(
                    text = "$count Active ${if (count == 1) "Warranty" else "Warranties"}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                modifier = Modifier.size(12.dp)
            )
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
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
        ) {
            Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Manual", fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = onImportClick,
            modifier = Modifier.weight(1f).height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
        ) {
            Icon(Icons.Default.FileDownload, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Import", fontWeight = FontWeight.SemiBold)
        }
    }
}

enum class RecoveredTimeframe {
    LIFETIME, YTD, MONTHLY
}

@Composable
fun FinancialSummaryHero(
    pendingValue: Double,
    lifetimeRecovered: Double,
    ytdRecovered: Double,
    monthlyRecovered: Double,
    daysUntilNext: Int?,
    remindersDaysBefore: Int,
    modifier: Modifier = Modifier
) {
    var timeframe by rememberSaveable { mutableStateOf(RecoveredTimeframe.LIFETIME) }

    val recoveredValue = when (timeframe) {
        RecoveredTimeframe.LIFETIME -> lifetimeRecovered
        RecoveredTimeframe.YTD -> ytdRecovered
        RecoveredTimeframe.MONTHLY -> monthlyRecovered
    }

    val timeframeLabel = when (timeframe) {
        RecoveredTimeframe.LIFETIME -> "Total Money Recovered"
        RecoveredTimeframe.YTD -> "YTD Recovered"
        RecoveredTimeframe.MONTHLY -> "Monthly Recovered"
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Pending Returns", color = (if (isSystemInDarkTheme()) Color.Black else Color.White).copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text("$" + String.format(Locale.US, "%.2f", pendingValue), color = if (isSystemInDarkTheme()) Color.Black else Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
                Box(modifier = Modifier.width(1.dp).height(40.dp).background((if (isSystemInDarkTheme()) Color.Black else Color.White).copy(alpha = 0.2f)))
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.clickable {
                        timeframe = when (timeframe) {
                            RecoveredTimeframe.LIFETIME -> RecoveredTimeframe.YTD
                            RecoveredTimeframe.YTD -> RecoveredTimeframe.MONTHLY
                            RecoveredTimeframe.MONTHLY -> RecoveredTimeframe.LIFETIME
                        }
                    }
                ) {
                    Text(timeframeLabel, color = (if (isSystemInDarkTheme()) Color.Black else Color.White).copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text("$" + String.format(Locale.US, "%.2f", recoveredValue), color = if (isSystemInDarkTheme()) MaterialTheme.colorScheme.background else MintAccent, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
            }
            
            if (daysUntilNext != null) {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = (if (isSystemInDarkTheme()) Color.Black else Color.White).copy(alpha = 0.1f))
                Spacer(modifier = Modifier.height(16.dp))
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = if (daysUntilNext <= remindersDaysBefore) Color(0xFFE11D48) else (if (isSystemInDarkTheme()) Color.Black else MintAccent),
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Next Deadline: ",
                        color = (if (isSystemInDarkTheme()) Color.Black else Color.White).copy(alpha = 0.7f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (daysUntilNext == 0) "Today!" else "$daysUntilNext ${if (daysUntilNext == 1) "Day" else "Days"} Left",
                        color = if (isSystemInDarkTheme()) Color.Black else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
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
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(70.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                    contentDescription = null,
                    tint = if (isSystemInDarkTheme()) Color.Black else MintAccent,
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
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Snap a photo of your latest store receipt. We'll automatically detect items, parse return policies, and set deadline reminders.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)),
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
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.Black)
        ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Color.White)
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
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualEntryDialog(
    onDismiss: () -> Unit,
    onConfirm: (itemName: String, merchant: String, price: Double, deadline: LocalDate, category: String) -> Unit
) {
    var itemName by remember { mutableStateOf("") }
    var merchant by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Other") }
    var deadline by remember { mutableStateOf(LocalDate.now().plusDays(30)) }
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

@Composable
fun FreeTierUsageCard(
    trackedItem: ReceiptItem?,
    onUpgradeClick: () -> Unit,
    onScanClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = if (trackedItem == null) onScanClick else ({}),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.onSecondaryFixedVariant),
        border = BorderStroke(1.dp, if (trackedItem == null) Color.Green.copy(alpha = 0.6f) else Color.Red.copy(alpha = 0.6f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FREE TRACKING SLOT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    letterSpacing = 1.sp
                )
                
                Surface(
                    color = if (trackedItem == null) Color.Green.copy(alpha = 0.15f) else Color.Red.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (trackedItem == null) "AVAILABLE" else "FULL",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(if (trackedItem == null) Color.White.copy(alpha = 0.15f) else Color.LightGray.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (trackedItem == null) "🔓" else "🔒", fontSize = 18.sp)
                }
                
                Spacer(modifier = Modifier.width(16.dp))
                
                Column {
                    Text(
                        text = trackedItem?.itemName ?: "Track Your First Item",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (trackedItem == null) "You have 1 free tracking slot." else "Delete this item to track another.",
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }
            }
            
            if (trackedItem != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onUpgradeClick,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Unlock Unlimited Tracking", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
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
                FinancialSummaryHero(
                    pendingValue = 0.0, 
                    lifetimeRecovered = 124.50,
                    ytdRecovered = 50.0,
                    monthlyRecovered = 25.0,
                    daysUntilNext = 5,
                    remindersDaysBefore = 3
                )
//                DashboardQuickActions(onManualClick = {}, onImportClick = {})
                EmptyStateContent(onScanReceiptClick = {})
            }
        }
    }
}

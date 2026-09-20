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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.presentation.ui.components.*
import com.davidkirsch.snapreturn.presentation.ui.utils.MerchantUtils
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.HomeViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SettingsViewModel
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import com.davidkirsch.snapreturn.presentation.utils.horizontalFadingEdges
import com.davidkirsch.snapreturn.presentation.utils.horizontalScrollbar
import com.davidkirsch.snapreturn.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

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
    viewModel: HomeViewModel,
    settingsViewModel: SettingsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    wishlistViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.WishlistViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    storePoliciesViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.StorePoliciesViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    warrantyViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.WarrantyViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    priceTrackingViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.PriceTrackingViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    onNavigateToEmailAuth: () -> Unit = {},
    onNavigateToReportIssue: () -> Unit = {},
    onNavigateToHelpFAQ: () -> Unit = {},
    onNavigateToMeetTheCreator: () -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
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
    val isSearchingWarranty by warrantyViewModel.isSearchingWarranty.collectAsState()
    val priceDropInfo by viewModel.priceDropInfo.collectAsState()

    val scanViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val scanState by scanViewModel.scanState.collectAsState()
    var pendingNavigationItem by remember { mutableStateOf<NavigationItem?>(null) }
    var showLeaveSelectionDialog by remember { mutableStateOf(false) }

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
        tasks.count { !it.isReturned && (it.returnDeadlineDate == null || !it.returnDeadlineDate!!.isBefore(currentDate)) }
    }
    val warrantiesCount = remember(tasks, currentDate) {
        tasks.count {
            val status = it.determineActiveCoverage(currentDate)
            status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.PrimaryStorePlanActive ||
            status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.ManufacturerWarrantyActive ||
            status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.CreditCardExtendedActive ||
            status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.CreditCardPurchaseProtectionActive
        }
    }
    val archiveCount = remember(tasks, currentDate) {
        tasks.count { it.isReturned || (it.returnDeadlineDate != null && it.returnDeadlineDate!!.isBefore(currentDate)) }
    }

    val authState by settingsViewModel.authState.collectAsState()
    val isSignedIn = authState is com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState.Authenticated
    val hasStorePolicyAccess = isSignedIn || isSubscribed

    val currentTab = selectedNavItem?.id ?: "home"
    var showLimitPaywall by remember { mutableStateOf(false) }
    var showActiveLimitDialog by remember { mutableStateOf(false) }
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

    val navigateToStorePolicies: (String?) -> Unit = { storeQuery ->
        if (!hasStorePolicyAccess) {
            showRegwall = true
        } else {
            storePoliciesViewModel.onSearchQueryChanged(storeQuery ?: "")
            viewModel.updateSelectedNavItem(
                NavigationItem("stores", "Store Policies", Icons.Default.Storefront, "Store Policies")
            )
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            when (val action = pendingAction) {
                is PendingCalendarAction.SaveEdit -> {
                    if (viewModel.saveTaskEdits(action.task)) {
                        viewModel.selectTaskForEdit(null)
                    }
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

    LaunchedEffect(Unit) {
        viewModel.limitReachedEvent.collect { message ->
            if (isSubscribed) {
                showActiveLimitDialog = true
            } else {
                showLimitPaywall = true
            }
        }
    }

    val maxActiveLimit by viewModel.maxActiveItemsLimit.collectAsState()

    // Custom Back Behavior: Always return to Home before exiting
    val isNotOnHome = currentTab != "home"
    val hasOverlayActive = selectedTaskForEdit != null || selectedTaskForView != null || selectedTaskForWarranty != null
    
    // Guarded navigation helper to enforce free tier / subscribed limits
    val navigateToScan = {
        val maxLimit = maxActiveLimit
        if (returnsCount >= maxLimit  || !isSubscribed && tasks.count() >= maxLimit) {
            if (!isSubscribed) {
                showLimitPaywall = true
            } else {
                showActiveLimitDialog = true
            }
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
                            "scan" -> "Scan"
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
                onNavigationItemClick = { item ->
                    if (currentTab == "scan" && scanState is com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanState.SelectItems) {
                        if (item.id != "scan") {
                            pendingNavigationItem = item
                            showLeaveSelectionDialog = true
                        }
                    } else {
                        if (item.id == "scan") {
                            navigateToScan()
                        } else {
                            if (item.id == "tasks") {
                                viewModel.updateTaskTypeFilter("Returns")
                                viewModel.updateCategoryFilter("All")
                            }
                            viewModel.updateSelectedNavItem(item)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (showLeaveSelectionDialog) {
            LeaveItemSelectionDialog(
                onConfirmLeave = {
                    showLeaveSelectionDialog = false
                    scanViewModel.reset()
                    val targetItem = pendingNavigationItem
                    pendingNavigationItem = null
                    if (targetItem != null) {
                        if (targetItem.id == "scan") {
                            navigateToScan()
                        } else {
                            if (targetItem.id == "tasks") {
                                viewModel.updateTaskTypeFilter("Returns")
                                viewModel.updateCategoryFilter("All")
                            }
                            viewModel.updateSelectedNavItem(targetItem)
                        }
                    }
                },
                onDismiss = {
                    showLeaveSelectionDialog = false
                    pendingNavigationItem = null
                }
            )
        }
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
                            cardBenefitRepository = warrantyViewModel.cardBenefitRepository,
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
                                warrantyViewModel.updateSerialNumber(warrantyTask, sn)
                            },
                            onSetCreditCardTier = { tierKey ->
                                warrantyViewModel.toggleCreditCardCoverage(warrantyTask, tierKey)
                            },
                            onSetPrimaryCoverage = { type ->
                                warrantyViewModel.setPreferredPrimaryCoverage(warrantyTask, type)
                            },
                            onLookupWarranty = {
                                warrantyViewModel.lookupWarrantyForItem(warrantyTask)
                            },
                            isSearching = isSearchingWarranty
                        )
                    }
                    editTask != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 150.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            TaskDetailEditCard(
                                task = editTask,
                                onSaveTask = { updatedTask ->
                                    if (viewModel.hasCalendarPermissions()) {
                                        if (viewModel.saveTaskEdits(updatedTask)) {
                                            viewModel.selectTaskForEdit(null)
                                        }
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
                                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 150.dp),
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
                                    if (viewModel.revertReturnedItem(it)) {
                                        viewModel.selectTaskForView(null)
                                        viewModel.clearPriceDropInfo()
                                    }
                                },
                                onViewWarranty = {
                                    viewModel.selectTaskForWarranty(it)
                                },
//                                onResetMatch = {
//                                    viewModel.resetItemMatch(it)
//                                },
                                barcodeManager = viewModel.barcodeManager,
                                onSaveTask = { updatedTask ->
                                    if (viewModel.saveTaskEdits(updatedTask)) {
                                        pendingAction = PendingCalendarAction.SaveEdit(updatedTask)
                                    }
                                },
                                rewardedAdManager = viewModel.rewardedAdManager,
                                onUpgradeClick = { showLimitPaywall = true },
                                onSearchProducts = { query, merchant, brand ->
                                    priceTrackingViewModel.searchProducts(query, merchant, brand)
                                },
                                onCorrectAndEnrich = { itemId, productId, imageUrl, title, brand ->
                                    priceTrackingViewModel.correctAndEnrichItem(itemId, productId, imageUrl, title, brand)
                                }
                            )
                        }
                    }
                    tab == "wishlist" -> {
                        WishlistScreen(viewModel = wishlistViewModel)
                    }
                    tab == "stores" -> {
                        StorePoliciesScreen(
                            viewModel = storePoliciesViewModel,
                            onScanReceiptForStore = { storeName ->
                                viewModel.updateSelectedNavItem(scanNavItem)
                            },
                            onNavigateToEmailAuth = onNavigateToEmailAuth
                        )
                    }
                    tab == "home" -> {
                        val activeTasks = remember(tasks, currentDate) { tasks.filter { !it.isReturned && (it.returnDeadlineDate == null || !it.returnDeadlineDate!!.isBefore(currentDate)) } }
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

                        val lastChanceWindow = maxOf(3, remindersDaysBefore)
                        val lastChance = remember(activeTasks, currentDate, lastChanceWindow) {
                            activeTasks.filter { it.returnDeadlineDate != null && ChronoUnit.DAYS.between(currentDate, it.returnDeadlineDate!!) <= lastChanceWindow }
                                .sortedWith(compareBy(nullsLast()) { it.returnDeadlineDate })
                        }
                        val safeActiveTasks = remember(activeTasks, lastChance) {
                            activeTasks.filterNot { item -> lastChance.any { it.id == item.id } }
                                .sortedWith(compareBy(nullsLast()) { it.returnDeadlineDate })
                        }

                        val daysUntilNext = remember(activeTasks, currentDate) {
                            activeTasks.mapNotNull { it.returnDeadlineDate }.minOfOrNull { ChronoUnit.DAYS.between(currentDate, it).toInt() }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 120.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // 1. Financial Summary Hero (shown when any item exists)
                            if (tasks.isNotEmpty()) {
                                item {
                                    FinancialSummaryHero(
                                        pendingValue = activeTasks.sumOf { it.totalPrice },
                                        lifetimeRecovered = lifetimeRecovered,
                                        ytdRecovered = ytdRecovered,
                                        monthlyRecovered = monthlyRecovered,
                                        daysUntilNext = daysUntilNext,
                                        remindersDaysBefore = lastChanceWindow
                                    )
                                }
                            }

                            // 2. Free Tier Slot Usage Card (shown for non-subscribers)
                            if (!isSubscribed) {
                                val freeLimit = viewModel.preferenceManager.maxActiveItemsFree
                                val usedCount = tasks.size.coerceAtMost(freeLimit)
                                item {
                                    FreeTierUsageCard(
                                        trackedItem = tasks.firstOrNull(),
                                        onUpgradeClick = { showLimitPaywall = true },
                                        onScanClick = navigateToScan,
                                        maxFreeSlots = freeLimit,
                                        usedSlotsCount = usedCount
                                    )
                                }
                            }

                            // 3. Quick Actions Bar
                            item {
                                QuickActionsHomeRow(
                                    warrantyCount = warrantiesCount,
                                    onScanClick = navigateToScan,
                                    onWarrantyClick = {
                                        viewModel.updateTaskTypeFilter("Warranties")
                                        viewModel.updateCategoryFilter("All")
                                        viewModel.updateSelectedNavItem(tasksNavItem)
                                    },
                                    onStorePoliciesClick = { navigateToStorePolicies(null) }
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                PriceProtectionRadarCard(
                                    activeValue = activeTasks.sumOf { it.totalPrice },
                                    activeCount = activeTasks.size,
                                    isProSubscriber = subscriptionTier == com.davidkirsch.snapreturn.domain.model.SubscriptionTier.PRO,
                                    onUpgradeClick = { showLimitPaywall = true }
                                )
                            }

                            // 4. Main State Section
                            if (tasks.isEmpty()) {
                                // CASE 1: No scanned items yet
                                item {
                                    EmptyStateContent(
                                        onScanReceiptClick = navigateToScan,
                                        onExplorePoliciesClick = { navigateToStorePolicies(null) }
                                    )
                                }
                            } else if (activeTasks.isEmpty() && !returnedTasks.isEmpty()) {
                                // CASE 4: All items returned!
                                item {
                                    AllReturnedSuccessCard(
                                        totalRecovered = lifetimeRecovered,
                                        returnedCount = returnedTasks.size,
                                        onScanNextClick = navigateToScan
                                    )
                                }
                            } else if (lastChance.isNotEmpty()) {
                                // CASE 3: 1 or more items in urgent return window (Spotlight ONLY urgent items)
                                item {
                                    UrgentReturnHeader(count = lastChance.size)
                                }

                                itemsIndexed(lastChance) { index, item ->
                                    val isLocked = !isSubscribed && tasks.indexOfFirst { it.id == item.id } >= viewModel.preferenceManager.maxActiveItemsFree
                                    SpotlightUrgentCard(
                                        task = item,
                                        currentDate = currentDate,
                                        remindersDaysBefore = lastChanceWindow,
                                        isLocked = isLocked,
                                        subscriptionTier = subscriptionTier,
                                        barcodeManager = viewModel.barcodeManager,
                                        onViewDetails = {
                                            if (isLocked) showLimitPaywall = true
                                            else viewModel.selectTaskForView(item)
                                        },
                                        onMarkReturned = {
                                            if (isLocked) showLimitPaywall = true
                                            else viewModel.markAsReturned(item)
                                        }
                                    )
                                }

                                item {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.updateTaskTypeFilter("Returns")
                                            viewModel.updateCategoryFilter("All")
                                            viewModel.updateSelectedNavItem(tasksNavItem)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                                        modifier = Modifier.fillMaxWidth().height(46.dp)
                                    ) {
                                        Text(
                                            "View All Tracked Items in Tracking Tab",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                }
                            } else {
                                // CASE 2: Scanned items exist, and ALL return windows are safe!
                                item {
                                    RetailerPolicyQuickLookupCard(
                                        onExploreStorePolicies = { storeQuery ->
                                            navigateToStorePolicies(storeQuery)
                                        }
                                    )
                                }

                                item {
                                    TipOfTheWeekCard(
                                        firstLaunchEpochDay = settingsViewModel.firstLaunchEpochDay,
                                        currentDate = currentDate
                                    )
                                }
                            }
                        }
                    }
                    tab == "tasks" -> {
                        val selectedCategory by viewModel.selectedCategoryFilter.collectAsState()
                        val selectedTypeFilter by viewModel.selectedTaskTypeFilter.collectAsState()

                        val activeTasksTotalValue = remember(tasks, currentDate) {
                            tasks.filter { !it.isReturned && (it.returnDeadlineDate == null || !it.returnDeadlineDate!!.isBefore(currentDate)) }
                                .sumOf { it.totalPrice }
                        }
                        
                        val filteredByTypeTasks = remember(tasks, selectedTypeFilter, currentDate) {
                            tasks.filter {
                                when (selectedTypeFilter) {
                                    "Returns" -> !it.isReturned && (it.returnDeadlineDate == null || !it.returnDeadlineDate!!.isBefore(currentDate))
                                    "Warranties" -> {
                                        val status = it.determineActiveCoverage(currentDate)
                                        status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.PrimaryStorePlanActive ||
                                        status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.ManufacturerWarrantyActive ||
                                        status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.CreditCardExtendedActive ||
                                        status is com.davidkirsch.snapreturn.domain.model.CoverageStatus.CreditCardPurchaseProtectionActive
                                    }
                                    "Archive" -> it.isReturned || (it.returnDeadlineDate != null && it.returnDeadlineDate!!.isBefore(currentDate))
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
                            contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp)
                        ) {
                            item {
                                TrackingHeaderBanner(
                                    activeTasksCount = returnsCount,
                                    activeTasksTotalValue = activeTasksTotalValue,
                                    warrantiesCount = warrantiesCount,
                                    archiveCount = archiveCount,
                                    selectedTypeFilter = selectedTypeFilter,
                                    onSelectTypeFilter = { type ->
                                        viewModel.updateTaskTypeFilter(type)
                                        viewModel.updateCategoryFilter("All")
                                    }
                                )
                            }

                            stickyHeader {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.background)
                                        .padding(horizontal = 20.dp)
                                        .padding(top = 12.dp, bottom = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { viewModel.updateSearchQuery(it) },
                                        placeholder = { Text("Search by item or merchant...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(18.dp),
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
                                            unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                        )
                                    )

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
                                            unlockedSlotsCount = viewModel.preferenceManager.maxActiveItemsFree,
                                            currentDate = currentDate,
                                            remindersDaysBefore = remindersDaysBefore,
                                            isSubscribed = isSubscribed,
                                            subscriptionTier = subscriptionTier,
                                            showSwipeHint = !swipeHintShown && filteredTasks.isNotEmpty(),
                                            hideExpiredReturnStatus = selectedTypeFilter == "Warranties",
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
                            onNavigateToMeetTheCreator = onNavigateToMeetTheCreator,
                            onReplayOnboarding = onNavigateToOnboarding,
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

    if (showActiveLimitDialog) {
        com.davidkirsch.snapreturn.presentation.ui.components.ActiveReturnLimitDialog(
            onDismiss = { showActiveLimitDialog = false },
            maxLimit = maxActiveLimit
        )
    }
}

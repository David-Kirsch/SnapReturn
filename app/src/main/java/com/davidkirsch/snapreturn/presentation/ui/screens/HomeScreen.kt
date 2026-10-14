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
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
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
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmptyStateViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SettingsViewModel
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import com.davidkirsch.snapreturn.presentation.utils.horizontalFadingEdges
import com.davidkirsch.snapreturn.presentation.utils.horizontalScrollbar
import com.davidkirsch.snapreturn.ui.theme.*
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.launch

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

// How many calendar days, starting from the day the scan-milestone offer is first shown to a
// user, it's allowed to keep appearing (still gated to at most once per day within that window
// -- see checkPromotionalOffers). After this many days from that first appearance, the offer
// stops showing to that user permanently, even if they still otherwise qualify.
private const val SCAN_MILESTONE_OFFER_WINDOW_DAYS = 3

// How many currently-active (not yet returned, not expired) items a free-tier user needs to
// have saved before the scan-milestone offer becomes eligible. Previously gated on a
// cumulative scan count; using active item count instead ties the offer to a moment that
// actually matters to the user -- having real items to track -- and it lines up with the
// free-tier active-item limit, so the offer tends to show right around when they'd otherwise
// hit that cap.
private const val SCAN_MILESTONE_OFFER_ITEM_COUNT_THRESHOLD = 3

// "Enjoying the app?" rating prompt (see RateAppBottomSheet / checkRateAppPrompt): shown
// right after the user finishes scanning and saving a receipt -- a moment they've just had a
// win, rather than an interruption the instant they open the app -- once they've proven some
// real engagement (scan count), spaced out so it never nags, and capped at a handful of total
// asks across all time.
private const val RATE_APP_PROMPT_SCAN_COUNT_THRESHOLD = 3
private const val RATE_APP_PROMPT_COOLDOWN_DAYS = 7
private const val RATE_APP_PROMPT_MAX_SHOWN_COUNT = 3

// Black Friday / Cyber Monday promo window: the day after Thanksgiving through Cyber Monday,
// inclusive. Thanksgiving is the 4th Thursday of November, which moves every year, so this is
// computed fresh from [year] rather than hardcoded as a fixed calendar date.
private fun blackFridayWeekWindow(year: Int): ClosedRange<LocalDate> {
    val thanksgiving = LocalDate.of(year, 11, 1)
        .with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY))
    val blackFriday = thanksgiving.plusDays(1)
    val cyberMonday = thanksgiving.plusDays(4)
    return blackFriday..cyberMonday
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    viewModel: EmptyStateViewModel,
    settingsViewModel: SettingsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    wishlistViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.WishlistViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    storePoliciesViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.StorePoliciesViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    onNavigateToEmailAuth: () -> Unit = {},
    onNavigateToReportIssue: () -> Unit = {},
    onNavigateToAssistant: () -> Unit = {},
    onNavigateToHelpFAQ: () -> Unit = {},
    onNavigateToMeetTheCreator: () -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
    onNavigateToInsights: () -> Unit = {},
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
    // Share -> SnapReturn with a product link: ask which item it's for.
    val sharedProductLink by viewModel.sharedProductLink.collectAsState()
    val pendingItemLink by viewModel.pendingItemLink.collectAsState()
    if (sharedProductLink != null) {
        SharedLinkItemPickerDialog(
            items = tasks,
            onPick = { viewModel.assignSharedLinkToItem(it) },
            onDismiss = { viewModel.clearSharedProductLink() }
        )
    }

    val scanViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val scanState by scanViewModel.scanState.collectAsState()
    val billingRepository = androidx.hilt.navigation.compose.hiltViewModel<com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel>().billingRepository
    var pendingNavigationItem by remember { mutableStateOf<NavigationItem?>(null) }
    var showLeaveSelectionDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    var currentDate by remember { mutableStateOf(LocalDate.now()) }

    var showScanMilestoneOffer by remember { mutableStateOf(false) }
    var showHolidayOffer by remember { mutableStateOf(false) }
    var showRateAppPrompt by remember { mutableStateOf(false) }

    // Two independent full-screen promotional offers can each be eligible on their own:
    // -- Scan-milestone: once a free user has SCAN_MILESTONE_OFFER_ITEM_COUNT_THRESHOLD or more
    //    currently-active items saved, at most once per calendar day, bounded to
    //    SCAN_MILESTONE_OFFER_WINDOW_DAYS calendar days from the first time it's ever shown (a
    //    user who didn't convert in the first few chances isn't nagged forever). Since this is
    //    the user's *current* active-item count (not a lifetime total), dropping back below the
    //    threshold -- e.g. after completing a return -- makes the offer ineligible again until
    //    they're back over it, same as the free-tier limit check itself.
    // -- Holiday (Black Friday / Cyber Monday): open to any FREE-tier user (no item-count
    //    requirement), while today falls within blackFridayWeekWindow, at most once per
    //    calendar day.
    // Both nudge the user toward the same upgrade, so they must never stack, and when a user
    // happens to qualify for both at once (e.g. crossing the item-count milestone during Black
    // Friday week) we don't want an arbitrary "whichever check runs first" tie-break -- we want
    // whichever offer is actually the better deal for the user right now. That means resolving
    // real prices via BillingUtils.findPromoOffer *before* deciding what to show, not just
    // picking one offer id over the other by priority.
    //
    // By design this whole check is NOT run right when a scan finishes (see the ON_RESUME guard
    // below); it's meant to greet the user on their next visit, not interrupt a scan already in
    // progress. Stops re-triggering on its own once the user subscribes, since subscriptionTier
    // will no longer be FREE.
    val checkPromotionalOffers = {
        val today = LocalDate.now()
        val todayEpochDay = today.toEpochDay()
        val prefs = viewModel.preferenceManager

        val activeItemsCount = tasks.count { item ->
            !item.isReturned && (item.returnDeadlineDate == null || !item.returnDeadlineDate!!.isBefore(today))
        }

        val milestoneFirstShownEpochDay = prefs.scanMilestoneOfferFirstShownEpochDay
        val milestoneWindowExpired = milestoneFirstShownEpochDay != 0L &&
            todayEpochDay - milestoneFirstShownEpochDay >= SCAN_MILESTONE_OFFER_WINDOW_DAYS
        val milestoneEligible = !milestoneWindowExpired &&
            subscriptionTier == com.davidkirsch.snapreturn.domain.model.SubscriptionTier.FREE &&
            activeItemsCount >= SCAN_MILESTONE_OFFER_ITEM_COUNT_THRESHOLD &&
            prefs.scanMilestoneOfferLastShownEpochDay != todayEpochDay

        val holidayEligible = today in blackFridayWeekWindow(today.year) &&
            subscriptionTier == com.davidkirsch.snapreturn.domain.model.SubscriptionTier.FREE &&
            prefs.holidayOfferLastShownEpochDay != todayEpochDay

        if (milestoneEligible || holidayEligible) {
            // Only resolve actual promo pricing when there's a real decision to make -- avoids
            // pointless product lookups on every resume for users eligible for neither.
            val subscriptionProducts = billingRepository.products.value.filter {
                it.productType == com.android.billingclient.api.BillingClient.ProductType.SUBS
            }
            val targetProduct = subscriptionProducts.firstOrNull {
                it.productId.contains("pro") && it.productId.contains("annual")
            } ?: subscriptionProducts.firstOrNull { it.productId.contains("annual") }

            // An offer only "counts" once it actually resolves to a real, Play Console-configured
            // promo price -- an offer that isn't set up yet (or whose product hasn't loaded) never
            // wins by default just because there was nothing to compare it against.
            val milestonePromo = if (milestoneEligible && targetProduct != null) {
                com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils.findPromoOffer(
                    targetProduct,
                    com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils.SCAN_MILESTONE_OFFER_ID
                )
            } else null
            val holidayPromo = if (holidayEligible && targetProduct != null) {
                com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils.findPromoOffer(
                    targetProduct,
                    com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils.HOLIDAY_OFFER_ID
                )
            } else null

            // Lowest actual price wins. Ties favor the milestone offer (arbitrary, but stable).
            val showMilestone = when {
                milestonePromo != null && holidayPromo != null ->
                    milestonePromo.discountedPriceMicros <= holidayPromo.discountedPriceMicros
                milestonePromo != null -> true
                else -> false
            }
            val showHoliday = holidayPromo != null && !showMilestone

            // Once an offer actually resolves a real price this check, it's considered "decided"
            // for today whether or not it's the one that ends up on screen -- both get marked
            // consumed for the day together, not just the winner. Without this, declining the
            // winner -- including just backing out of the Play Billing sheet, which resumes this
            // Activity exactly like backgrounding/foregrounding the app does, re-running this
            // whole check -- would immediately surface the loser as a second promotional
            // interruption in the same day, defeating the point of picking a single best offer.
            // An offer that never resolved a price at all this check (not configured in Play
            // Console yet, or products hadn't loaded) is left untouched so it can still be
            // retried later today once it's actually available.
            if (milestonePromo != null) {
                if (showMilestone && milestoneFirstShownEpochDay == 0L) {
                    prefs.scanMilestoneOfferFirstShownEpochDay = todayEpochDay
                }
                prefs.scanMilestoneOfferLastShownEpochDay = todayEpochDay
            }
            if (holidayPromo != null) {
                prefs.holidayOfferLastShownEpochDay = todayEpochDay
            }

            if (showMilestone) {
                showScanMilestoneOffer = true
            } else if (showHoliday) {
                showHolidayOffer = true
            }
        }
    }

    // Independent of the subscription-promo checks above: nudges an engaged user to rate the
    // app, or send feedback instead if they're not happy. Called right after a scan+save
    // completes (see the ScanScreen's onReceiptScanned callback below) rather than on app
    // resume -- catching the user right after a moment of real value instead of the instant
    // they open the app. Still checked against the promo dialogs' state so at most one
    // interruption ever fires at a time. See PreferenceManager's rateAppPrompt* fields for how
    // repeats are capped.
    val checkRateAppPrompt = {
        val prefs = viewModel.preferenceManager
        val todayEpochDay = LocalDate.now().toEpochDay()
        val cooldownElapsed = prefs.rateAppPromptLastShownEpochDay == 0L ||
            todayEpochDay - prefs.rateAppPromptLastShownEpochDay >= RATE_APP_PROMPT_COOLDOWN_DAYS

        val eligible = !showScanMilestoneOffer &&
            !showHolidayOffer &&
            !prefs.rateAppPromptDismissedForGood &&
            prefs.scanCount >= RATE_APP_PROMPT_SCAN_COUNT_THRESHOLD &&
            prefs.rateAppPromptShownCount < RATE_APP_PROMPT_MAX_SHOWN_COUNT &&
            cooldownElapsed

        // Temporary diagnostic logging -- filter Logcat on "RateAppPrompt" to see exactly
        // which gate blocked it on a given run. Safe to remove once this is confirmed working.
        android.util.Log.d(
            "RateAppPrompt",
            "checkRateAppPrompt: eligible=$eligible " +
                "showScanMilestoneOffer=$showScanMilestoneOffer showHolidayOffer=$showHolidayOffer " +
                "dismissedForGood=${prefs.rateAppPromptDismissedForGood} " +
                "scanCount=${prefs.scanCount} (need >= $RATE_APP_PROMPT_SCAN_COUNT_THRESHOLD) " +
                "shownCount=${prefs.rateAppPromptShownCount} (need < $RATE_APP_PROMPT_MAX_SHOWN_COUNT) " +
                "cooldownElapsed=$cooldownElapsed lastShownEpochDay=${prefs.rateAppPromptLastShownEpochDay} today=$todayEpochDay"
        )

        if (eligible) {
            prefs.rateAppPromptLastShownEpochDay = todayEpochDay
            val newCount = prefs.incrementRateAppPromptShownCount()
            if (newCount >= RATE_APP_PROMPT_MAX_SHOWN_COUNT) {
                // That was the last one we'll ever show -- stop asking this user for good.
                prefs.rateAppPromptDismissedForGood = true
            }
            showRateAppPrompt = true
            android.util.Log.d("RateAppPrompt", "showRateAppPrompt = true")
        }
    }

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
                // Play Billing doesn't push updates for changes made outside this process
                // (cancel/downgrade in the Play Store app, natural expiration) -- re-query on
                // every resume so tier-gated UI doesn't go stale until Settings or a relaunch.
                viewModel.refreshSubscriptionStatus()
                // Guard against the scan flow itself: returning from the ML Kit document
                // scanner (an external Activity, launched via startIntentSenderForResult in
                // ScanScreen) fires this same ON_RESUME before the receipt has even been OCR'd
                // yet -- Android delivers that activity result callback (which flips scanState
                // to ProcessingImage) before ON_RESUME, so gating on Idle reliably tells a real
                // "user reopened the app" resume apart from this transient mid-scan one, which
                // is exactly the distinction we want: this offer should greet the user on their
                // next visit, never interrupt a scan in progress.
                if (scanState is com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanState.Idle) {
                    checkPromotionalOffers()
                }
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

    // Shared between the scrollable content below (the haze "source") and
    // BottomNavigationBar (which reads it to blur that content as it shows
    // through the translucent cradle bar) -- see BottomNavigationBar.kt.
    val hazeState = rememberHazeState()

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
                hazeState = hazeState,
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
                .hazeSource(state = hazeState)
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
                            cardBenefitRepository = viewModel.cardBenefitRepository,
                            onExportReceipt = {
                                coroutineScope.launch {
                                    com.davidkirsch.snapreturn.presentation.utils.ShareHelper.shareProofOfPurchase(context, warrantyTask)
                                }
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
                            onSetCreditCardTier = { tierKey ->
                                viewModel.toggleCreditCardCoverage(warrantyTask.id, tierKey)
                            },
                            onSetPrimaryCoverage = { type ->
                                viewModel.setPreferredPrimaryCoverage(warrantyTask.id, type)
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
                                    // receiptId lets the server search around the store's
                                    // address on that receipt (local-only store offers).
                                    viewModel.searchProducts(query, merchant, brand, viewTask.receiptId)
                                },
                                onCorrectAndEnrich = { itemId, productId, imageUrl, title, brand ->
                                    viewModel.correctAndEnrichItem(itemId, productId, imageUrl, title, brand)
                                },
                                showZipTip = viewModel.preferenceManager.userPostalCode.isBlank(),
                                onSearchFromLink = { link, merchant ->
                                    viewModel.searchProductsFromLink(link, merchant, viewTask.receiptId)
                                },
                                pendingProductLink = pendingItemLink?.takeIf { it.first == viewTask.id }?.second,
                                onPendingProductLinkConsumed = { viewModel.consumePendingItemLink() }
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
                                        remindersDaysBefore = lastChanceWindow,
                                        onViewInsightsClick = onNavigateToInsights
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
                                            style = AppTextStyles.TitleLabel,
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
                                // Ask about rating right after the user's just had a win --
                                // finished scanning and saving an item -- rather than the
                                // instant they next open the app.
                                checkRateAppPrompt()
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
                            onNavigateToAssistant = onNavigateToAssistant,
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
            billingRepository = billingRepository,
            activity = context as android.app.Activity,
            currentTier = subscriptionTier
        )
    }

    if (showScanMilestoneOffer) {
        ScanMilestoneOfferDialog(
            onDismiss = { showScanMilestoneOffer = false },
            billingRepository = billingRepository,
            activity = context as android.app.Activity
        )
    }

    if (showHolidayOffer) {
        HolidayOfferDialog(
            onDismiss = { showHolidayOffer = false },
            billingRepository = billingRepository,
            activity = context as android.app.Activity,
            windowEnd = blackFridayWeekWindow(LocalDate.now().year).endInclusive
        )
    }

    if (showRateAppPrompt) {
        com.davidkirsch.snapreturn.presentation.ui.components.RateAppBottomSheet(
            onDismiss = { showRateAppPrompt = false },
            onRateOnPlayStore = {
                showRateAppPrompt = false
                viewModel.preferenceManager.rateAppPromptDismissedForGood = true
                val packageName = context.packageName
                try {
                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("market://details?id=$packageName")
                        ).apply {
                            setPackage("com.android.vending")
                        }
                    )
                } catch (e: android.content.ActivityNotFoundException) {
                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
                        )
                    )
                }
            },
            onReportBug = {
                showRateAppPrompt = false
                onNavigateToReportIssue()
            },
            onContactDeveloper = {
                showRateAppPrompt = false
                val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                    data = android.net.Uri.parse("mailto:")
                    putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf("David@SnapReturn.app"))
                    putExtra(android.content.Intent.EXTRA_SUBJECT, "Contacting you via SnapReturn")
                }
                try {
                    context.startActivity(intent)
                } catch (e: Exception) {
                    android.widget.Toast.makeText(
                        context,
                        "No email client found",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    if (showActiveLimitDialog) {
        com.davidkirsch.snapreturn.presentation.ui.components.ActiveReturnLimitDialog(
            onDismiss = { showActiveLimitDialog = false },
            maxLimit = maxActiveLimit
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
                    style = AppTextStyles.Caption,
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
                    style = AppTextStyles.TitleLabel,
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
fun QuickActionsHomeRow(
    warrantyCount: Int,
    onScanClick: () -> Unit,
    onWarrantyClick: () -> Unit,
    onStorePoliciesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (warrantyCount != 0) {
            Button(
                onClick = onWarrantyClick,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "🛡️View Warranties",
                    style = AppTextStyles.TitleLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Button(
                onClick = onScanClick,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = if (isSystemInDarkTheme()) Color.Black else Color.White
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(
                    Icons.Default.PhotoCamera,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "Scan Receipt",
                    style = AppTextStyles.TitleLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OutlinedButton(
            onClick = onStorePoliciesClick,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.weight(1f).height(48.dp)
        ) {
            Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                "Store Policies",
                style = AppTextStyles.TitleLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
    modifier: Modifier = Modifier,
    onViewInsightsClick: (() -> Unit)? = null
) {
    var timeframe by rememberSaveable { mutableStateOf(RecoveredTimeframe.LIFETIME) }

    val recoveredValue = when (timeframe) {
        RecoveredTimeframe.LIFETIME -> lifetimeRecovered
        RecoveredTimeframe.YTD -> ytdRecovered
        RecoveredTimeframe.MONTHLY -> monthlyRecovered
    }

    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF0F766E), // Deep Emerald Teal
            Color(0xFF0A3337), // Rich Midnight Teal
            Color(0xFF071B1E)  // Dark Obsidian Teal
        )
    )

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A3337)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradientBrush)
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                // Timeframe Selector Tabs for Saved Value
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FINANCIAL SUMMARY",
                        style = AppTextStyles.TitleLabel,
                        color = MintAccent,
                        letterSpacing = 1.2.sp
                    )

                    Surface(
                        color = Color.White.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                    ) {
                        Row(
                            modifier = Modifier.padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            RecoveredTimeframe.entries.forEach { tf ->
                                val isSelected = timeframe == tf
                                val label = when (tf) {
                                    RecoveredTimeframe.LIFETIME -> "Total"
                                    RecoveredTimeframe.YTD -> "YTD"
                                    RecoveredTimeframe.MONTHLY -> "Month"
                                }
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { timeframe = tf },
                                    color = if (isSelected) MintAccent else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = AppTextStyles.TitleLabel,
                                        color = if (isSelected) Color(0xFF042F2E) else Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Main Financial Metrics Split Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Pending Value Metric
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.15f),
                                shape = CircleShape,
                                modifier = Modifier.size(20.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.HourglassTop,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Pending Returns",
                                color = Color.White.copy(alpha = 0.75f),
                                style = AppTextStyles.TitleLabel
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = CurrencyFormatter.format(pendingValue),
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(48.dp)
                            .background(Color.White.copy(alpha = 0.15f))
                    )

                    // Recovered / Saved Metric
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = when (timeframe) {
                                    RecoveredTimeframe.LIFETIME -> "Total Saved"
                                    RecoveredTimeframe.YTD -> "YTD Saved"
                                    RecoveredTimeframe.MONTHLY -> "Monthly Saved"
                                },
                                color = MintAccent,
                                style = AppTextStyles.TitleLabel
                            )
                            Surface(
                                color = MintAccent.copy(alpha = 0.2f),
                                shape = CircleShape,
                                modifier = Modifier.size(20.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                        contentDescription = null,
                                        tint = MintAccent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = CurrencyFormatter.format(recoveredValue),
                            color = MintAccent,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Alert Banner Strip if active deadlines exist
                if (daysUntilNext != null) {
                    val isUrgent = daysUntilNext <= remindersDaysBefore
                    Surface(
                        color = if (isUrgent) Color(0xFF2D1016) else Color.White.copy(alpha = 0.1f),
                        border = BorderStroke(
                            1.dp,
                            if (isUrgent) Color(0xFFF43F5E).copy(alpha = 0.6f) else Color.White.copy(alpha = 0.18f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isUrgent) Icons.Default.NotificationsActive else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isUrgent) Color(0xFFFF6B81) else MintAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = if (isUrgent) "Urgent Return Window" else "Return Window Safe",
                                        color = Color.White,
                                        style = AppTextStyles.TitleLabel
                                    )
                                    Text(
                                        text = if (daysUntilNext == 0) "Return window closes Today!" else "$daysUntilNext ${if (daysUntilNext == 1) "day" else "days"} remaining until deadline",
                                        color = Color.White.copy(alpha = 0.8f),
                                        style = AppTextStyles.Caption
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Surface(
                                color = if (isUrgent) Color(0xFFE11D48) else MintAccent.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (daysUntilNext == 0) "DUE TODAY" else if (isUrgent) "ACTION REQ" else "SAFE",
                                    style = AppTextStyles.TitleLabel,
                                    color = if (isUrgent) Color.White else MintAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Full Insights Link Bar
                if (onViewInsightsClick != null) {
                    Surface(
                        onClick = onViewInsightsClick,
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BarChart,
                                    contentDescription = null,
                                    tint = MintAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "View Spending & Savings Insights",
                                    color = Color.White,
                                    style = AppTextStyles.TitleLabel
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MintAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PriceProtectionRadarCard(
    activeValue: Double,
    activeCount: Int,
    isProSubscriber: Boolean,
    modifier: Modifier = Modifier,
    onUpgradeClick: () -> Unit = {}
) {
    Card(
        onClick = {
            if (!isProSubscriber) {
                onUpgradeClick()
            }
        },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isProSubscriber) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
            else Color(0xFFF59E0B).copy(alpha = 0.3f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = if (isProSubscriber) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color(0xFFF59E0B).copy(alpha = 0.12f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isProSubscriber) Icons.Filled.TrendingDown else Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = if (isProSubscriber) MaterialTheme.colorScheme.primary else Color(0xFFF59E0B),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Price Drop Protection",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = if (isProSubscriber) PrimaryEmerald.copy(alpha = 0.15f) else Color(0xFFF59E0B).copy(alpha = 0.15f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (isProSubscriber) "PRO ACTIVE" else "PRO FEATURE",
                                maxLines = 1,
                                style = AppTextStyles.TitleLabel,
                                color = if (isProSubscriber) PrimaryEmerald else Color(0xFFD97706),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isProSubscriber) {
                            if (activeCount == 0) "Add an item to start monitoring for price drops." else "Monitoring " + CurrencyFormatter.format(activeValue) + " across $activeCount ${if (activeCount == 1) "item" else "items"} for price drops."
                        } else {
                            "Monitors " + if (CurrencyFormatter.format(activeValue) != "$0.00") "${CurrencyFormatter.format(activeValue)} in purchases for price drops during return windows. Upgrade to Pro to activate." else "purchases for price drops during return windows. Upgrade to Pro to activate."
                        },
                        style = AppTextStyles.Caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
fun RetailerPolicyQuickLookupCard(
    onExploreStorePolicies: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = { onExploreStorePolicies(null) },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Know Before You Buy",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Instant return rules for 100+ top retailers",
                            style = AppTextStyles.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(14.dp)
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val popularStores = listOf(
                    "Target" to "90 Days",
                    "Best Buy" to "14 Days",
                    "Amazon" to "30 Days",
                    "Nordstrom" to "Unlimited",
                    "Costco" to "90 Days",
                    "Apple" to "14 Days"
                )
                items(popularStores) { (store, window) ->
                    Surface(
                        onClick = { onExploreStorePolicies(store) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(store, style = AppTextStyles.TitleLabel, color = MaterialTheme.colorScheme.onSurface)
                            Text("• $window", style = AppTextStyles.Caption, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

data class ShoppingTip(
    val title: String,
    val description: String
)

val WEEKLY_SHOPPING_TIPS = listOf(
    ShoppingTip("Return Window Reminders", "Most major retailers like Target and Amazon offer a 30-day return window, but warehouse clubs like Costco extend theirs up to 90 days."),
    ShoppingTip("Receipt Management", "Snap a photo of your receipt immediately after purchase to protect yourself against faded ink and lost paper slips."),
    ShoppingTip("Restocking Fees", "Always check return policies before buying high-ticket electronics; some stores charge up to a 15% restocking fee on opened items."),
    ShoppingTip("Price Protection", "Many credit cards offer price protection, refunding you the difference if an item you bought drops in price within 30 to 60 days."),
    ShoppingTip("Holiday Return Extensions", "Retailers typically start extending their holiday return windows in early November, often giving you until late January to make returns."),
    ShoppingTip("Gift Receipts", "Always ask for a gift receipt when buying items for others so they get the full return window instead of relying on your purchase date."),
    ShoppingTip("Store Credit Traps", "Returning an item without a receipt usually means you'll only get store credit at the item's lowest historical markdown price."),
    ShoppingTip("Warranty Registration", "Registering your high-end appliances or electronics online right after purchase often gives you bonus months of manufacturer support."),
    ShoppingTip("Open-Box Disclaimers", "Buying open-box items from major electronics retailers usually shortens or completely voids the standard manufacturer warranty."),
    ShoppingTip("Receipt Storage Legibility", "Thermal receipt paper fades quickly in heat and sunlight; digital backups guarantee your return barcode remains readable."),
    ShoppingTip("Final Sale Exceptions", "Items marked as clearance or final sale can rarely be returned, even if they are completely unopened."),
    ShoppingTip("Cross-Border Returns", "Purchasing items while traveling internationally can complicate returns, as stores often require you to process them in the original country of purchase."),
    ShoppingTip("Original Packaging Requirements", "Many electronics and appliance retailers require original boxes and all accessories to process a return without penalty fees."),
    ShoppingTip("Store Membership Perks", "Retail loyalty programs often extend your standard return window by an extra 30 to 60 days automatically."),
    ShoppingTip("Tag Attachment Rules", "Leaving clothing tags attached is often mandatory for a full refund; removing them can trigger store return rejections."),
    ShoppingTip("Online Order Return Shipping", "Some online-only retailers deduct return shipping costs directly from your refund unless you drop items off in-store."),
    ShoppingTip("Return Window Resets", "Exchanging an item for a different size or color usually resets your return window from the exchange date rather than the original purchase."),
    ShoppingTip("Debit vs. Credit Card Protections", "Paying with a debit card rarely offers the built-in purchase protection or extended warranties that come standard with credit cards."),
    ShoppingTip("Restocking Fee Thresholds", "Some luxury and appliance stores waive restocking fees if the product packaging has never been unsealed."),
    ShoppingTip("Store App Receipts", "Scanning your store loyalty app barcode at checkout automatically stores a digital receipt in their system, eliminating the need to keep paper slips."),
    ShoppingTip("Price Match Guarantees", "Many major retailers will match lower online prices within 14 days of purchase if you bring proof to customer service."),
    ShoppingTip("Return Window Grace Periods", "If a return deadline falls on a Sunday or holiday when the store is closed, most customer service desks will honor the return on the following business day."),
    ShoppingTip("Restocking Fee Exclusions", "Defective or damaged items are legally exempt from store restocking fees, regardless of the retailer's standard policy."),
    ShoppingTip("Mail-In Return Timelines", "When mailing back an online return, the window usually requires the package to be postmarked by the deadline, not necessarily delivered back to the warehouse by then.")
)

@Composable
fun TipOfTheWeekCard(
    firstLaunchEpochDay: Long,
    modifier: Modifier = Modifier,
    currentDate: LocalDate = LocalDate.now()
) {
    val weeksElapsed = (ChronoUnit.WEEKS.between(
        LocalDate.ofEpochDay(firstLaunchEpochDay),
        currentDate
    ).toInt()).coerceAtLeast(0)

    val currentTip = WEEKLY_SHOPPING_TIPS[weeksElapsed % WEEKLY_SHOPPING_TIPS.size]

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = CircleShape,
                        color = Color(0xFFF59E0B).copy(alpha = 0.15f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("💡", fontSize = 16.sp)
                        }
                    }
                    Text(
                        text = "Tip of the Week",
                        style = AppTextStyles.TitleLabel,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "UPDATES WEEKLY",
                        style = AppTextStyles.TitleLabel,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = currentTip.title,
                    style = AppTextStyles.TitleLabel,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = currentTip.description,
                    style = AppTextStyles.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
fun UrgentReturnHeader(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                color = Color(0xFFE11D48).copy(alpha = 0.12f),
                shape = CircleShape,
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = Color(0xFFE11D48),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = "Last Chance Returns",
                style = AppTextStyles.TitleLabel,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun SpotlightUrgentCard(
    task: ReceiptItem,
    currentDate: LocalDate,
    remindersDaysBefore: Int,
    isLocked: Boolean,
    subscriptionTier: com.davidkirsch.snapreturn.domain.model.SubscriptionTier,
    barcodeManager: BarcodeManager,
    onViewDetails: () -> Unit,
    onMarkReturned: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val daysUntil = task.returnDeadlineDate?.let { ChronoUnit.DAYS.between(currentDate, it).toInt() }
    val formatter = java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy")
    val deadlineStr = task.returnDeadlineDate?.format(formatter) ?: "Unknown"

    val imageUrlToLoad = remember(task.stockImageUrl, task.merchantFaviconUrl) {
        if (!task.stockImageUrl.isNullOrBlank()) task.stockImageUrl
        else if (!task.merchantFaviconUrl.isNullOrBlank()) task.merchantFaviconUrl
        else null
    }

    val merchantLogo = remember(task.merchantName) {
        MerchantUtils.getMerchantLogo(context, task.merchantName)
    }

    val categoryIcon = remember(task.category) {
        when (task.category.lowercase()) {
            "clothing" -> Icons.Default.Checkroom
            "electronics" -> Icons.Default.Devices
            "jewelry" -> Icons.Default.Diamond
            "accessories" -> Icons.Default.Watch
            "home" -> Icons.Default.Home
            "groceries" -> Icons.Default.LocalGroceryStore
            else -> Icons.Default.ShoppingCart
        }
    }

    val barcodeBitmap = remember(task.barcodeValue, task.barcodeFormat) {
        task.barcodeValue?.takeIf { it.isNotBlank() }?.let { value ->
            barcodeManager.generateCleanBarcode(value, task.barcodeFormat)
        }
    }

    val hasBarcode = !task.barcodeValue.isNullOrBlank() && barcodeBitmap != null
    val hasReceipt = !task.imageUri.isNullOrBlank()

    var showFullBarcodeDialog by remember { mutableStateOf(false) }
    var showFullReceiptDialog by remember { mutableStateOf(false) }

    val imgColorFilter = remember(isLocked) {
        if (isLocked) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }

    val primaryButtonText = if (isLocked) {
        if (hasBarcode) "Unlock Barcode" else if (hasReceipt) "Unlock Receipt" else "Unlock Details"
    } else {
        if (hasBarcode) "View Barcode" else if (hasReceipt) "View Receipt" else "View Details"
    }

    val primaryButtonIcon = if (isLocked) {
        Icons.Default.Lock
    } else {
        if (hasBarcode) Icons.Default.Receipt else if (hasReceipt) Icons.AutoMirrored.Filled.ReceiptLong else Icons.Default.Info
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isLocked) {
                if (isSystemInDarkTheme()) Color.DarkGray.copy(alpha = 0.2f) else Color(0xFFF3F4F6)
            } else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
            else Color(0xFFF43F5E).copy(alpha = 0.35f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isLocked) 0.dp else 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onViewDetails() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isLocked) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier
                        .size(96.dp)
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp)
                        .rotate(-15f)
                        .alpha(0.08f),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .alpha(if (isLocked) 0.6f else 1.0f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        else Color(0xFFE11D48).copy(alpha = 0.12f),
                        border = BorderStroke(
                            1.dp,
                            if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                            else Color(0xFFE11D48).copy(alpha = 0.25f)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (isLocked) "🔒 ITEM LOCKED" else if (daysUntil == 0) "﹗DUE TODAY" else "RETURN WITHIN $daysUntil DAYS ($deadlineStr)",
                            style = AppTextStyles.TitleLabel,
                            color = if (isLocked) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFE11D48),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!imageUrlToLoad.isNullOrBlank()) {
                                AsyncImage(
                                    model = imageUrlToLoad,
                                    contentDescription = task.itemName,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Fit,
                                    colorFilter = imgColorFilter
                                )
                            } else if (!task.merchantFaviconUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = task.merchantFaviconUrl,
                                    contentDescription = task.merchantName,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Fit,
                                    colorFilter = imgColorFilter
                                )
                            } else if (merchantLogo != null) {
                                Image(
                                    painter = painterResource(id = merchantLogo),
                                    contentDescription = task.merchantName,
                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                    contentScale = ContentScale.Fit,
                                    colorFilter = imgColorFilter
                                )
                            } else {
                                Icon(
                                    imageVector = categoryIcon,
                                    contentDescription = task.category,
                                    tint = if (isLocked) Color.Gray else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.itemName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isLocked) Color.Gray else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = task.merchantName,
                            style = AppTextStyles.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = CurrencyFormatter.format(task.totalPrice, task.currency),
                        style = AppTextStyles.TitleLabel,
                        color = if (isLocked) Color.Gray else MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (isLocked) {
                                onViewDetails()
                            } else {
                                if (hasBarcode) {
                                    showFullBarcodeDialog = true
                                } else if (hasReceipt) {
                                    showFullReceiptDialog = true
                                } else {
                                    onViewDetails()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLocked) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
                            contentColor = if (isLocked) MaterialTheme.colorScheme.onSurfaceVariant else if (isSystemInDarkTheme()) Color.Black else Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Icon(
                            imageVector = primaryButtonIcon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = primaryButtonText,
                            style = AppTextStyles.TitleLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onMarkReturned,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isLocked) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primary
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Mark Returned",
                            style = AppTextStyles.TitleLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    // Full Barcode Viewer Dialog
    if (showFullBarcodeDialog && barcodeBitmap != null && task.barcodeValue != null) {
        BarcodeViewerDialog(
            barcodeBitmap = barcodeBitmap,
            barcodeValue = task.barcodeValue,
            onDismiss = { showFullBarcodeDialog = false }
        )
    }

    // Full Receipt Image Dialog
    if (showFullReceiptDialog && !task.imageUri.isNullOrBlank()) {
        Dialog(
            onDismissRequest = { showFullReceiptDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                ZoomableImage(
                    model = task.imageUri,
                    contentDescription = "Full Receipt",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                IconButton(
                    onClick = { showFullReceiptDialog = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AllReturnedSuccessCard(
    totalRecovered: Double,
    returnedCount: Int,
    onScanNextClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, PrimaryEmerald.copy(alpha = 0.3f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.size(60.dp),
                shape = CircleShape,
                color = PrimaryEmerald.copy(alpha = 0.15f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = PrimaryEmerald,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "All Returns Completed!",
                    style = AppTextStyles.TitleLabel,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "You've returned $returnedCount ${if (returnedCount == 1) "item" else "items"} and recovered ${CurrencyFormatter.format(totalRecovered)}.",
                    style = AppTextStyles.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Button(
                onClick = onScanNextClick,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = if (isSystemInDarkTheme()) Color.Black else Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Scan Next Receipt",
                    fontWeight = FontWeight.Bold,
                    color = if (isSystemInDarkTheme()) Color.Black else Color.White
                )
            }
        }
    }
}

@Composable
fun TrackingHeaderBanner(
    activeTasksCount: Int,
    activeTasksTotalValue: Double,
    warrantiesCount: Int,
    archiveCount: Int,
    selectedTypeFilter: String = "Returns",
    onSelectTypeFilter: (String) -> Unit = {}
) {
    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            TealPrimary,
            DarkTeal,
            Color(0xFF0F3A40)
        )
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = DarkTeal,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .background(gradientBrush)
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "SMART TRACKING & PROTECTION",
                            style = AppTextStyles.TitleLabel,
                            color = MintAccent,
                            letterSpacing = 1.2.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = CurrencyFormatter.format(activeTasksTotalValue),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "Total value in active return window",
                            style = AppTextStyles.Caption,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.15f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.BarChart,
                                contentDescription = null,
                                tint = MintAccent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val returnsSelected = selectedTypeFilter == "Returns"
                    Surface(
                        onClick = { onSelectTypeFilter("Returns") },
                        color = if (returnsSelected) MintAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(
                            if (returnsSelected) 1.5.dp else 1.dp,
                            if (returnsSelected) MintAccent else Color.White.copy(alpha = 0.18f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = null,
                                tint = if (returnsSelected) MintAccent else Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "$activeTasksCount Returnables",
                                style = AppTextStyles.TitleLabel,
                                color = if (returnsSelected) MintAccent else Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    val warrantiesSelected = selectedTypeFilter == "Warranties"
                    Surface(
                        onClick = { onSelectTypeFilter("Warranties") },
                        color = if (warrantiesSelected) MintAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(
                            if (warrantiesSelected) 1.5.dp else 1.dp,
                            if (warrantiesSelected) MintAccent else Color.White.copy(alpha = 0.18f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = if (warrantiesSelected) MintAccent else Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "$warrantiesCount Warranties",
                                style = AppTextStyles.TitleLabel,
                                color = if (warrantiesSelected) MintAccent else Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    val archiveSelected = selectedTypeFilter == "Archive"
                    Surface(
                        onClick = { onSelectTypeFilter("Archive") },
                        color = if (archiveSelected) MintAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(
                            if (archiveSelected) 1.5.dp else 1.dp,
                            if (archiveSelected) MintAccent else Color.White.copy(alpha = 0.18f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Archive,
                                contentDescription = null,
                                tint = if (archiveSelected) MintAccent else Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "$archiveCount Archive",
                                style = AppTextStyles.TitleLabel,
                                color = if (archiveSelected) MintAccent else Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateContent(
    onScanReceiptClick: () -> Unit,
    onExplorePoliciesClick: () -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = if (isSystemInDarkTheme()) Color.Black else MintAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Smart Return Protection",
                        style = AppTextStyles.ScreenHeader,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Never miss a return window or waste money again. Snap a photo of any receipt to track deadlines automatically.",
                        style = AppTextStyles.Caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                }

                Button(
                    onClick = onScanReceiptClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = if (isSystemInDarkTheme()) Color.Black else Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Scan Your First Receipt",
                        style = AppTextStyles.TitleLabel,
                        color = if (isSystemInDarkTheme()) Color.Black else Color.White
                    )
                }

                OutlinedButton(
                    onClick = onExplorePoliciesClick,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                ) {
                    Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Look Up Retailer Store Policies", style = AppTextStyles.TitleLabel)
                }
            }
        }

        // Value Pillars Grid
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "How SnapReturn Works",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                GuideStep(icon = "📸", title = "1. Receipt Extraction", description = "Snap paper or e-receipts. Items, merchant & return window are extracted in seconds.")
                GuideStep(icon = "🔔", title = "2. Smart Calendar Alerts", description = "Receive timely reminders before return deadlines close so your money is always safe.")
                GuideStep(icon = "🛡️", title = "3. Digital Proof & Warranties", description = "Barcodes, receipts, and warranty coverage stored safely in one location.")
            }
        }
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
                style = AppTextStyles.TitleLabel,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = AppTextStyles.Caption,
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
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Manual Return Entry", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary) },
        confirmButton = {
            Button(
                onClick = {
                    if (itemName.isNotBlank() && merchant.isNotBlank()) {
                        onConfirm(itemName, merchant, price.toDoubleOrNull() ?: 0.0, deadline, category)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Add Item", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                    )
                )
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Merchant / Store") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                    )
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
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                        )
                    )

                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .height(56.dp)
                            .padding(top = 8.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                            .clickable { showDatePicker = true }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = deadline.format(java.time.format.DateTimeFormatter.ofPattern("MMM dd")),
                                style = AppTextStyles.TitleLabel,
                                color = MaterialTheme.colorScheme.onSurface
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
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                        )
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
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.primary,
            headlineContentColor = MaterialTheme.colorScheme.primary,
            todayContentColor = MaterialTheme.colorScheme.primary,
            todayDateBorderColor = MaterialTheme.colorScheme.primary,
            selectedDayContainerColor = MaterialTheme.colorScheme.primary,
            selectedDayContentColor = Color.White,
            dayContentColor = MaterialTheme.colorScheme.onSurface,
            weekdayContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            navigationContentColor = MaterialTheme.colorScheme.primary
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
                }) { Text("OK", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    modifier: Modifier = Modifier,
    maxFreeSlots: Int = 1,
    usedSlotsCount: Int = if (trackedItem != null) 1 else 0
) {
    Surface(
        onClick = if (usedSlotsCount < maxFreeSlots) onScanClick else onUpgradeClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    shape = CircleShape,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(if (usedSlotsCount < maxFreeSlots) "🔓" else "🔒", fontSize = 14.sp)
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (usedSlotsCount == 0) {
                            "$maxFreeSlots Free ${if (maxFreeSlots == 1) "Slot" else "Slots"} Available"
                        } else {
                            "Free ${if (maxFreeSlots == 1) "Slot" else "Slots"} Used ($usedSlotsCount/$maxFreeSlots)"
                        },
                        style = AppTextStyles.TitleLabel,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (trackedItem != null) {
                Button(
                    onClick = onUpgradeClick,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = if (isSystemInDarkTheme()) Color.Black else Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        text = "Unlock Pro",
                        style = AppTextStyles.TitleLabel,
                        color = if (isSystemInDarkTheme()) Color.Black else Color.White
                    )
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "FREE TIER",
                        style = AppTextStyles.TitleLabel,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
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

/**
 * Shown when a product link is shared to SnapReturn: pick which item the link is for. Items still
 * returnable come first, and among those the ones without a matched product (most likely the
 * reason the user went looking for a link).
 */
@Composable
private fun SharedLinkItemPickerDialog(
    items: List<com.davidkirsch.snapreturn.domain.model.ReceiptItem>,
    onPick: (com.davidkirsch.snapreturn.domain.model.ReceiptItem) -> Unit,
    onDismiss: () -> Unit
) {
    val choices = remember(items) {
        items.filter { !it.isReturned }
            .sortedWith(
                compareByDescending<com.davidkirsch.snapreturn.domain.model.ReceiptItem> { it.isWithinReturnWindow }
                    .thenByDescending { it.productId.isNullOrBlank() }
                    .thenByDescending { it.createdAt }
            )
            .take(30)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Which item is this link for?", fontWeight = FontWeight.Bold) },
        text = {
            if (choices.isEmpty()) {
                Text("Scan a receipt first, then share the product's link to match it to that item.")
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(choices) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(item) }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(item.itemName, style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Text(
                                listOfNotNull(
                                    item.merchantName.takeIf { it.isNotBlank() },
                                    if (item.productId.isNullOrBlank()) "Not matched yet" else null
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

package com.davidkirsch.snapreturn

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.presentation.ui.screens.HomeScreen
import com.davidkirsch.snapreturn.presentation.ui.screens.HelpFAQScreen
import com.davidkirsch.snapreturn.presentation.ui.screens.ReportIssueScreen
import com.davidkirsch.snapreturn.presentation.ui.screens.AssistantChatScreen
import com.davidkirsch.snapreturn.presentation.ui.screens.MeetTheCreatorScreen
import com.davidkirsch.snapreturn.presentation.ui.screens.SplashScreen
import com.davidkirsch.snapreturn.presentation.ui.screens.InsightsScreen
import com.davidkirsch.snapreturn.presentation.ui.screens.auth.EmailAuthScreen
import com.davidkirsch.snapreturn.presentation.ui.screens.onboarding.*
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmailAuthViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmptyStateViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SettingsViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SplashViewModel
import com.davidkirsch.snapreturn.ui.theme.SnapReturnTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferenceManager: PreferenceManager

    @Inject
    lateinit var analyticsManager: AnalyticsManager

    @Inject
    lateinit var syncManager: com.davidkirsch.snapreturn.data.repository.SyncManager

    private var homeViewModel: EmptyStateViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        setContent {
            SnapReturnTheme {
                AppNavigation(preferenceManager, analyticsManager, syncManager) { vm ->
                    homeViewModel = vm
                    handleIntent(intent)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        
        android.util.Log.d("MainActivity", "Handling intent: ${intent.action}")

        // Share -> SnapReturn from a store's app or website: a product link to match an item to.
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val shared = listOfNotNull(
                intent.getStringExtra(Intent.EXTRA_TEXT),
                intent.getStringExtra(Intent.EXTRA_SUBJECT)
            ).joinToString(" ")
            if (shared.isNotBlank()) {
                homeViewModel?.onProductLinkShared(shared)
                // Handled -- don't let a re-delivery (e.g. rotation) show the picker again.
                intent.action = Intent.ACTION_MAIN
            }
            return
        }

        // App Link from a calendar event ("Open in SnapReturn: https://snapreturn-2026.web.app/item/<id>?receiptId=<id>")
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            val uri = intent.data!!
            val segments = uri.pathSegments
            val index = segments.indexOf("item")
            val itemId = if (index != -1) segments.getOrNull(index + 1) else null
            if (!itemId.isNullOrBlank()) {
                val receiptId = uri.getQueryParameter("receiptId")
                android.util.Log.i("MainActivity", "Deep link opened for item: $itemId (receiptId: $receiptId)")
                homeViewModel?.openItemFromDeepLink(itemId, receiptId)
                return
            }
        }

        val extras = intent.extras
        if (extras != null) {
            for (key in extras.keySet()) {
                android.util.Log.d("MainActivity", "Intent Extra: $key = ${extras.get(key)}")
            }
        }

        // Firebase Console campaigns can carry custom data "screen" (e.g. a holiday
        // "Snap your receipts" push with screen = scan) to open a specific tab on tap.
        if ((extras?.getString("screen") ?: intent.getStringExtra("screen")) == "scan") {
            homeViewModel?.updateSelectedNavItem(
                com.davidkirsch.snapreturn.presentation.ui.screens.NavigationItem(
                    "scan", "Scan", Icons.Filled.DocumentScanner, "Scan"
                )
            )
            return
        }

        val action = extras?.getString("action") ?: intent.getStringExtra("action")
        if (action == "price_drop") {
            val receiptId = extras?.getString("receiptId")
            val itemId = extras?.getString("itemId")
            
            if (itemId == null) {
                android.util.Log.w("MainActivity", "Price drop action received but itemId is null")
                return
            }

            // FCM Data payloads are always strings. Handle both Double (from local intent) and String (from FCM)
            val cheaperPrice = when (val price = extras?.get("cheaperPrice")) {
                is Double -> price
                is String -> price.toDoubleOrNull() ?: 0.0
                else -> 0.0
            }
            
            val merchantName = extras?.getString("merchantName") ?: ""
            val shoppingUrl = extras?.getString("shoppingUrl") ?: extras?.getString("shopping_url") ?: ""
            val listingsJson = extras?.getString("listingsJson") ?: extras?.getString("listings_json")

            android.util.Log.i("MainActivity", "Price drop detected for item: $itemId at $merchantName. Price: $cheaperPrice")
            homeViewModel?.handlePriceDropNotification(
                receiptId = receiptId ?: "",
                itemId = itemId,
                cheaperPrice = cheaperPrice,
                merchantName = merchantName,
                shoppingUrl = shoppingUrl,
                listingsJson = listingsJson
            )
        }
    }
}

@Composable
fun AppNavigation(
    preferenceManager: PreferenceManager,
    analyticsManager: AnalyticsManager,
    syncManager: com.davidkirsch.snapreturn.data.repository.SyncManager,
    onViewModelInit: (EmptyStateViewModel) -> Unit = {}
) {
    val navController = rememberNavController()
    val homeViewModel: EmptyStateViewModel = hiltViewModel()
    val splashViewModel: SplashViewModel = hiltViewModel()
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    
    LaunchedEffect(homeViewModel) {
        onViewModelInit(homeViewModel)
    }

    val authState by settingsViewModel.authState.collectAsState()

    // Whether the last known state was a permanent account (null until the first state
    // arrives), so a guest -> account switch can be logged as a login and the reverse as a
    // sign-out, without counting the session restored on every app launch.
    var wasSignedIn by remember { mutableStateOf<Boolean?>(null) }

    // Sync Analytics User ID whenever Auth State changes
    LaunchedEffect(authState) {
        analyticsManager.refreshInternalTraffic()
        when (val state = authState) {
            is UserAuthState.Authenticated -> {
                analyticsManager.setUserId(state.user.uid)
                analyticsManager.setUserAccountType("signed_in")
                if (wasSignedIn == false) {
                    val providers = state.user.providerData.map { it.providerId }
                    val method = when {
                        "google.com" in providers -> "google"
                        "password" in providers -> "email"
                        else -> "other"
                    }
                    analyticsManager.logLogin(method)
                }
                wasSignedIn = true
            }
            is UserAuthState.Guest -> {
                // Anonymous users are tracked by device ID to avoid inflating user counts
                analyticsManager.setUserId(null)
                analyticsManager.setUserAccountType("guest")
                if (wasSignedIn == true) analyticsManager.logSignOut()
                wasSignedIn = false
            }
            UserAuthState.Unauthenticated -> {
                analyticsManager.setUserId(null)
            }
        }
    }

    // True while the user is replaying onboarding from Help/Home rather than seeing it on
    // first launch, so the two can be told apart in the onboarding funnel.
    var onboardingIsReplay by remember { mutableStateOf(false) }

    // Screen tracking for full-screen destinations. The "home" route hosts the bottom-nav
    // tabs, which HomeScreen tracks itself (tab_home, tab_tasks, ...).
    DisposableEffect(navController) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            val route = destination.route ?: return@OnDestinationChangedListener
            if (route != "home") {
                analyticsManager.logScreenView(route)
            }
            val stepIndex = ONBOARDING_ROUTES.indexOf(route)
            if (stepIndex >= 0) {
                if (stepIndex == 0) analyticsManager.logOnboardingStarted(onboardingIsReplay)
                analyticsManager.logOnboardingStepViewed(stepIndex + 1, route, onboardingIsReplay)
            }
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }
    
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        analyticsManager.logOnboardingCompleted(
            calendarPermissionGranted = results.isNotEmpty() && results.values.all { it },
            isReplay = onboardingIsReplay
        )
        onboardingIsReplay = false
        // Even if denied, we move forward. The app will handle missing perms gracefully.
        preferenceManager.onboardingCompleted = true
        syncManager.fetchRemoteConfig()
        navController.navigate("home") {
            popUpTo("onboarding_1") { inclusive = true }
        }
    }

    val postLoginCalendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            homeViewModel.syncMissingCalendarEvents(force = true)
        }
    }

    val triggerCalendarSync = {
        if (homeViewModel.hasCalendarPermissions()) {
            homeViewModel.syncMissingCalendarEvents(force = true)
        } else {
            postLoginCalendarPermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            )
        }
    }

    NavHost(navController = navController, startDestination = "splash") {
        composable("splash") {
            LaunchedEffect(Unit) {
                splashViewModel.initialize()
            }
            SplashScreen(
                onTimeout = {
                    val isCompleted = preferenceManager.onboardingCompleted
                    android.util.Log.d("MainActivity", "Splash timeout. Onboarding completed flag: $isCompleted")
                    val nextDestination = if (isCompleted) "home" else "onboarding_1"
                    navController.navigate(nextDestination) {
                        popUpTo("splash") { inclusive = true }
                    }
                }
            )
        }
        // Onboarding Flow
        composable("onboarding_1") {
            OnboardingScreenOne(
                onNextClick = { navController.navigate("onboarding_2") }
            )
        }
        composable("onboarding_2") {
            OnboardingScreenTwo(
                onNextClick = { navController.navigate("onboarding_gesture") }
            )
        }
        composable("onboarding_gesture") {
            OnboardingScreenGesture(
                onNextClick = { navController.navigate("onboarding_3") }
            )
        }
        composable("onboarding_3") {
            OnboardingScreenThree(
                onRequestPermissionsClick = { 
                    calendarPermissionLauncher.launch(
                        arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                    )
                }
            )
        }

        // Main App Flow
        composable("home") {
            HomeScreen(
                viewModel = homeViewModel,
                onNavigateToEmailAuth = { navController.navigate("email_auth") },
                onNavigateToReportIssue = { navController.navigate("report_issue") },
                onNavigateToAssistant = { navController.navigate("assistant_chat") },
                onNavigateToHelpFAQ = { navController.navigate("help_faq") },
                onNavigateToMeetTheCreator = { navController.navigate("meet_the_creator") },
                onNavigateToOnboarding = {
                    onboardingIsReplay = true
                    navController.navigate("onboarding_1")
                },
                onNavigateToInsights = { navController.navigate("insights") },
                onLoginSuccess = triggerCalendarSync
            )
        }

        composable("insights") {
            InsightsScreen(
                viewModel = homeViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable("report_issue") {
            ReportIssueScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable("assistant_chat") {
            AssistantChatScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable("help_faq") {
            HelpFAQScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToReportIssue = { navController.navigate("report_issue") },
                onNavigateToAssistant = if (preferenceManager.assistantChatEnabled) {
                    { navController.navigate("assistant_chat") }
                } else {
                    null
                },
                onReplayOnboarding = {
                    onboardingIsReplay = true
                    preferenceManager.resetOnboarding()
                    navController.navigate("onboarding_1")
                }
            )
        }

        composable("meet_the_creator") {
            MeetTheCreatorScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable("email_auth") {
            val emailAuthViewModel: EmailAuthViewModel = hiltViewModel()
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val authState by settingsViewModel.authState.collectAsState()
            
            EmailAuthScreen(
                viewModel = emailAuthViewModel,
                authState = authState,
                onBack = { navController.popBackStack() },
                onSuccess = { navController.popBackStack() },
                onLoginSuccess = triggerCalendarSync
            )
        }
    }
}

/** Onboarding routes in order; used for the onboarding_step_viewed funnel. */
private val ONBOARDING_ROUTES = listOf("onboarding_1", "onboarding_2", "onboarding_gesture", "onboarding_3")

package com.davidkirsch.snapreturn

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.davidkirsch.snapreturn.presentation.ui.screens.SplashScreen
import com.davidkirsch.snapreturn.presentation.ui.screens.auth.EmailAuthScreen
import com.davidkirsch.snapreturn.presentation.ui.screens.onboarding.*
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmailAuthViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmptyStateViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SettingsViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SplashViewModel
import com.davidkirsch.snapreturn.ui.theme.SnapReturnTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferenceManager: PreferenceManager

    @Inject
    lateinit var analyticsManager: AnalyticsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        setContent {
            SnapReturnTheme {
                AppNavigation(preferenceManager, analyticsManager)
            }
        }
    }
}

@Composable
fun AppNavigation(
    preferenceManager: PreferenceManager,
    analyticsManager: AnalyticsManager
) {
    val navController = rememberNavController()
    val homeViewModel: EmptyStateViewModel = hiltViewModel()
    val splashViewModel: SplashViewModel = hiltViewModel()
    val settingsViewModel: SettingsViewModel = hiltViewModel()

    val authState by settingsViewModel.authState.collectAsState()

    // Sync Analytics User ID whenever Auth State changes
    LaunchedEffect(authState) {
        when (val state = authState) {
            is UserAuthState.Authenticated -> {
                analyticsManager.setUserId(state.user.uid)
            }
            is UserAuthState.Guest -> {
                // Anonymous users are tracked by device ID to avoid inflating user counts
                analyticsManager.setUserId(null)
            }
            UserAuthState.Unauthenticated -> {
                analyticsManager.setUserId(null)
            }
        }
    }
    
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // Even if denied, we move forward. The app will handle missing perms gracefully.
        preferenceManager.onboardingCompleted = true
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
                onNavigateToHelpFAQ = { navController.navigate("help_faq") },
                onLoginSuccess = triggerCalendarSync
            )
        }

        composable("report_issue") {
            ReportIssueScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable("help_faq") {
            HelpFAQScreen(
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

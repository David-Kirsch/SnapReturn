package com.snapreturn.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.snapreturn.app.data.local.PreferenceManager
import com.snapreturn.app.presentation.ui.screens.HomeScreen
import com.snapreturn.app.presentation.ui.screens.NavigationItem
import com.snapreturn.app.presentation.ui.screens.SplashScreen
import com.snapreturn.app.presentation.ui.screens.onboarding.*
import com.snapreturn.app.presentation.ui.viewmodel.EmptyStateViewModel
import com.snapreturn.app.presentation.ui.viewmodel.ScanViewModel
import com.snapreturn.app.ui.theme.SnapReturnTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferenceManager: PreferenceManager

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        setContent {
            SnapReturnTheme {
                AppNavigation(preferenceManager)
            }
        }
    }
}

@Composable
fun AppNavigation(preferenceManager: PreferenceManager) {
    val navController = rememberNavController()
    val homeViewModel: EmptyStateViewModel = hiltViewModel()
    
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // Even if denied, we move forward. The app will handle missing perms gracefully.
        preferenceManager.onboardingCompleted = true
        navController.navigate("home") {
            popUpTo("onboarding_1") { inclusive = true }
        }
    }

    NavHost(navController = navController, startDestination = "splash") {
        composable("splash") {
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
                viewModel = homeViewModel
            )
        }
    }
}

package com.receipt2task.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.receipt2task.app.di.ServiceLocator
import com.receipt2task.app.presentation.ui.screens.EmptyStateScreen
import com.receipt2task.app.presentation.ui.screens.PlaceholderScreen
import com.receipt2task.app.presentation.ui.screens.ScanScreen
import com.receipt2task.app.presentation.ui.viewmodel.EmptyStateViewModel
import com.receipt2task.app.ui.theme.Receipt2TaskTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        // Initialize ServiceLocator dependencies
        ServiceLocator.initializeDatabase(this)
        
        setContent {
            Receipt2TaskTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    
    // Create ViewModel for Home screen
    val homeViewModel = remember {
        EmptyStateViewModel(ServiceLocator.getGetUpcomingDeadlinesUseCase())
    }
    
    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            EmptyStateScreen(
                viewModel = homeViewModel,
                onScanClick = {
                    navController.navigate("scan")
                },
                onNavigationItemClick = { item ->
                    when (item.id) {
                        "tasks" -> navController.navigate("tasks")
                        "scan" -> navController.navigate("scan")
                        "categories" -> navController.navigate("categories")
                        "settings" -> navController.navigate("settings")
                    }
                }
            )
        }
        composable("scan") {
            ScanScreen(
                onReceiptScanned = { _ ->
                    navController.popBackStack("home", inclusive = false)
                },
                onBack = {
                    navController.popBackStack()
                }
            )
        }
        composable("tasks") {
            PlaceholderScreen(title = "Tasks", onBack = { navController.popBackStack() })
        }
        composable("categories") {
            PlaceholderScreen(title = "Categories", onBack = { navController.popBackStack() })
        }
        composable("settings") {
            PlaceholderScreen(title = "Settings", onBack = { navController.popBackStack() })
        }
    }
}
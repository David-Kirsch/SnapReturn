package com.receipt2task.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.receipt2task.app.presentation.ui.screens.HomeScreen
import com.receipt2task.app.presentation.ui.screens.CategoriesScreen
import com.receipt2task.app.presentation.ui.screens.PlaceholderScreen
import com.receipt2task.app.presentation.ui.screens.ScanScreen
import com.receipt2task.app.presentation.ui.viewmodel.EmptyStateViewModel
import com.receipt2task.app.ui.theme.Receipt2TaskTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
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
    val homeViewModel: EmptyStateViewModel = hiltViewModel()
    
    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                viewModel = homeViewModel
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
    }
}
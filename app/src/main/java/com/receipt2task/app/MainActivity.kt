package com.receipt2task.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.receipt2task.app.presentation.ui.screens.EmptyStateScreen
import com.receipt2task.app.ui.theme.Receipt2TaskTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Receipt2TaskTheme {
                EmptyStateScreen()
            }
        }
    }
}
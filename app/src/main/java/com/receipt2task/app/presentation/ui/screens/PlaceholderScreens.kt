package com.receipt2task.app.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receipt2task.app.BuildConfig
import com.receipt2task.app.presentation.utils.DeadlineReminderWorker
import com.receipt2task.app.presentation.utils.ShakeDetector

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceholderScreen(
    title: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showTriggerButton by remember { mutableStateOf(false) }

    // Shake detection for debug mode
    if (BuildConfig.DEBUG && title == "Settings") {
        DisposableEffect(Unit) {
            val detector = ShakeDetector(context) {
                showTriggerButton = true
            }
            detector.start()
            onDispose {
                detector.stop()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFFE8EBEF), Color(0xFFC0C5D0))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "$title Coming Soon",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E2022)
                )
                
                Text(
                    text = "We're working on this feature!",
                    color = Color(0xFF5A6065)
                )

                if (title == "Settings" && showTriggerButton) {
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Button(
                        onClick = { DeadlineReminderWorker.runOnceNow(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF287983))
                    ) {
                        Text("Trigger Test Notification")
                    }
                    
                    Text(
                        text = "(Requires a task expiring tomorrow)",
                        fontSize = 12.sp,
                        color = Color(0xFF5A6065)
                    )
                }
            }
        }
    }
}

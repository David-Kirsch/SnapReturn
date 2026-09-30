package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.davidkirsch.snapreturn.ui.theme.AppTextStyles
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.BuildConfig
import com.davidkirsch.snapreturn.presentation.utils.DeadlineReminderWorker
import com.davidkirsch.snapreturn.presentation.utils.ShakeDetector

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceholderScreen(
    title: String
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "$title Coming Soon",
                    style = AppTextStyles.ScreenHeader,
                    color = MaterialTheme.colorScheme.onSurface
                )
                
                Text(
                    text = "We're working on this feature!",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (title == "Settings" && showTriggerButton) {
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Button(
                        onClick = { DeadlineReminderWorker.runOnceNow(context) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Trigger Test Notification")
                    }
                    
                    Text(
                        text = "(Requires a task expiring tomorrow)",
                        style = AppTextStyles.Caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

package com.receipt2task.app.presentation.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receipt2task.app.presentation.ui.viewmodel.SettingsViewModel
import com.receipt2task.app.ui.theme.TextDark
import com.receipt2task.app.ui.theme.TextMuted
import com.receipt2task.app.BuildConfig
import com.receipt2task.app.presentation.utils.DeadlineReminderWorker
import com.receipt2task.app.presentation.utils.ShakeDetector

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val remindersEnabled by viewModel.remindersEnabled.collectAsState()
    val remindersDaysBefore by viewModel.remindersDaysBefore.collectAsState()
    
    var showTriggerButton by remember { mutableStateOf(false) }

    // Shake detection for debug mode
    if (BuildConfig.DEBUG) {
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

    val appVersion = remember {
        try {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            packageInfo.versionName ?: "1.0.0"
        } catch (e: Exception) {
            "1.0.0"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Notification Settings Card
        SettingsCard(title = "Reminders") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Enable Notifications",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextDark
                    )
                    Text(
                        text = "Receive alerts before return deadlines",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }
                Switch(
                    checked = remindersEnabled,
                    onCheckedChange = { viewModel.toggleReminders(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF287983)
                    )
                )
            }

            if (remindersEnabled) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color.White.copy(alpha = 0.3f))
                
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Notify me $remindersDaysBefore ${if (remindersDaysBefore == 1) "day" else "days"} before",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextDark
                    )
                    Slider(
                        value = remindersDaysBefore.toFloat(),
                        onValueChange = { viewModel.setRemindersDaysBefore(it.toInt()) },
                        valueRange = 1f..14f,
                        steps = 13,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF287983),
                            activeTrackColor = Color(0xFF287983),
                            inactiveTrackColor = Color.White.copy(alpha = 0.5f)
                        )
                    )
                }
            }
        }

        // App Info Card
        SettingsCard(title = "App Info") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Version",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextDark
                )
                Text(
                    text = appVersion,
                    fontSize = 16.sp,
                    color = TextMuted
                )
            }
        }

        if (showTriggerButton) {
            SettingsCard(title = "Debug Tools") {
                Button(
                    onClick = { DeadlineReminderWorker.runOnceNow(context) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF287983))
                ) {
                    Text("Trigger Test Notification")
                }
                Text(
                    text = "Requires a task expiring in $remindersDaysBefore ${if (remindersDaysBefore == 1) "day" else "days"}",
                    fontSize = 12.sp,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Credits Section
        val instagramUrl = "https://www.instagram.com/davidkirsch_nyc/"
        val onInstagramClick = {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(instagramUrl))
            context.startActivity(intent)
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Made with ❤️ in NYC by:",
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = Color.White
            )
            Column(
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onInstagramClick() },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "David Kirsch",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White,
                )
                Text(
                    text = "@davidkirsch_nyc",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White,
                )
            }
            Spacer(modifier = Modifier.height(100.dp)) // Bottom Nav spacing
        }
    }
}

@Composable
fun SettingsCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.padding(start = 4.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0x80BDE0E2))
                .padding(16.dp),
            content = content
        )
    }
}

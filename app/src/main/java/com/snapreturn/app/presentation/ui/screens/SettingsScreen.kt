package com.snapreturn.app.presentation.ui.screens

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
import com.snapreturn.app.presentation.ui.viewmodel.SettingsViewModel
import com.snapreturn.app.ui.theme.TextDark
import com.snapreturn.app.ui.theme.TextMuted
import com.snapreturn.app.BuildConfig
import com.snapreturn.app.presentation.utils.DeadlineReminderWorker
import com.snapreturn.app.presentation.utils.ShakeDetector

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val remindersEnabled by viewModel.remindersEnabled.collectAsState()
    val remindersDaysBefore by viewModel.remindersDaysBefore.collectAsState()
    val reminderHour by viewModel.reminderHour.collectAsState()
    val reminderMinute by viewModel.reminderMinute.collectAsState()
    val priorityHighThreshold by viewModel.priorityHighThreshold.collectAsState()
    val priorityMediumThreshold by viewModel.priorityMediumThreshold.collectAsState()
    
    var showTimePicker by remember { mutableStateOf(false) }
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
                
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color.White.copy(alpha = 0.3f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTimePicker = true }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Reminder Time",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextDark
                        )
                        Text(
                            text = remember(reminderHour, reminderMinute) {
                                val hour = if (reminderHour % 12 == 0) 12 else reminderHour % 12
                                val amPm = if (reminderHour < 12) "AM" else "PM"
                                String.format("%d:%02d %s", hour, reminderMinute, amPm)
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF287983)
                        )
                    }
                    Text(
                        text = "Edit",
                        fontSize = 14.sp,
                        color = Color(0xFF287983),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Priority Thresholds Card
        SettingsCard(title = "Priority Thresholds") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "Define your priority levels based on item price.",
                    fontSize = 12.sp,
                    color = TextMuted
                )
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "High (H) ≥",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        OutlinedTextField(
                            value = priorityHighThreshold.toString(),
                            onValueChange = { 
                                it.toIntOrNull()?.let { amount -> viewModel.setPriorityHighThreshold(amount) }
                            },
                            prefix = { Text("$") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF287983),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                                focusedContainerColor = Color.White.copy(alpha = 0.3f),
                                unfocusedContainerColor = Color.White.copy(alpha = 0.3f)
                            )
                        )
                    }
                    
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Medium (M) ≥",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        OutlinedTextField(
                            value = priorityMediumThreshold.toString(),
                            onValueChange = { 
                                it.toIntOrNull()?.let { amount -> viewModel.setPriorityMediumThreshold(amount) }
                            },
                            prefix = { Text("$") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF287983),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                                focusedContainerColor = Color.White.copy(alpha = 0.3f),
                                unfocusedContainerColor = Color.White.copy(alpha = 0.3f)
                            )
                        )
                    }
                }
                
                Text(
                    text = "Items below $$priorityMediumThreshold will be marked as Low (L).",
                    fontSize = 11.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(top = 4.dp)
                )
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

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = reminderHour,
            initialMinute = reminderMinute
        )
        
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setReminderTime(timePickerState.hour, timePickerState.minute)
                    showTimePicker = false
                }) {
                    Text("OK", color = Color(0xFF287983))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(state = timePickerState)
                }
            }
        )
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

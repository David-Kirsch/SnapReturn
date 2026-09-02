package com.davidkirsch.snapreturn.presentation.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Sync
import com.davidkirsch.snapreturn.presentation.ui.components.PaywallBottomSheet
import com.davidkirsch.snapreturn.presentation.ui.components.RegwallBottomSheet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SettingsViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmptyStateViewModel
import com.davidkirsch.snapreturn.ui.theme.*
import com.davidkirsch.snapreturn.BuildConfig
import com.davidkirsch.snapreturn.presentation.utils.DeadlineReminderWorker
import com.davidkirsch.snapreturn.presentation.utils.ShakeDetector
import com.davidkirsch.snapreturn.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    emptyStateViewModel: EmptyStateViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    billingViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    onNavigateToEmailAuth: () -> Unit = {},
    onNavigateToReportIssue: () -> Unit = {},
    onNavigateToHelpFAQ: () -> Unit = {},
    onNavigateToStorePolicies: () -> Unit = {},
    onLoginSuccess: () -> Unit = {}
) {
    val context = LocalContext.current
    val billingRepository = billingViewModel.billingRepository
    val isSubscribed by billingRepository.isSubscribed.collectAsState()
    val subscriptionTier by billingRepository.subscriptionTier.collectAsState()
    val products by billingRepository.products.collectAsState()
    
    val authState by viewModel.authState.collectAsState()
    val isSignedIn = authState is com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState.Authenticated
    val hasStorePolicyAccess = isSignedIn || isSubscribed

    var showPaywall by remember { mutableStateOf(false) }
    var showRegwall by remember { mutableStateOf(false) }
    var showThankYouDialog by remember { mutableStateOf(false) }
    var tippedProductId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        billingRepository.startConnection()
        billingRepository.tipEvent.collect { productId ->
            tippedProductId = productId
            showThankYouDialog = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loginSuccessEvent.collect {
            onLoginSuccess()
        }
    }
    val remindersEnabled by viewModel.remindersEnabled.collectAsState()
//...
    val remindersDaysBefore by viewModel.remindersDaysBefore.collectAsState()
    val reminderHour by viewModel.reminderHour.collectAsState()
    val reminderMinute by viewModel.reminderMinute.collectAsState()
    val priorityHighThreshold by viewModel.priorityHighThreshold.collectAsState()
    val priorityMediumThreshold by viewModel.priorityMediumThreshold.collectAsState()
    
    val isAuthenticating by viewModel.isAuthenticating.collectAsState()
    
    val showMergeDialog by viewModel.showMergeDialog.collectAsState()
    val pendingMergeEmail by viewModel.pendingMergeEmail.collectAsState()
    
    val showDeleteConfirmation by viewModel.showDeleteConfirmation.collectAsState()
    
    var highThresholdText by remember { mutableStateOf(priorityHighThreshold.toString()) }
    var mediumThresholdText by remember { mutableStateOf(priorityMediumThreshold.toString()) }

    // Synchronize local text state with ViewModel changes (e.g. from preference loading)
    LaunchedEffect(priorityHighThreshold) {
        if (priorityHighThreshold.toString() != highThresholdText) {
            highThresholdText = priorityHighThreshold.toString()
        }
    }
    LaunchedEffect(priorityMediumThreshold) {
        if (priorityMediumThreshold.toString() != mediumThresholdText) {
            mediumThresholdText = priorityMediumThreshold.toString()
        }
    }
    
    var showTimePicker by remember { mutableStateOf(false) }
    var showTriggerButton by remember { mutableStateOf(false) }

    if (BuildConfig.DEBUG) {
        DisposableEffect(Unit) {
            val detector = ShakeDetector(context) { showTriggerButton = true }
            detector.start()
            onDispose { detector.stop() }
        }
    }

    val appVersion = remember {
        try {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            packageInfo.versionName ?: "1.0.0"
        } catch (e: Exception) { "1.0.0" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->
            if (results.values.all { it }) {
                emptyStateViewModel.syncMissingCalendarEvents(force = true)
            }
        }

        // Account Section
        SettingsCard(title = "Account") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (val state = authState) {
                    is com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState.Authenticated -> {
                        val hasEmailProvider = remember(state.user) {
                            state.user.providerData.any { it.providerId == com.google.firebase.auth.EmailAuthProvider.PROVIDER_ID }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Signed in as",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = state.user.email ?: "User",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(onClick = { viewModel.signOut() }) {
                                Text("Sign Out", color = Color.Red.copy(alpha = 0.7f))
                            }
                        }

                        if (!hasEmailProvider) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onNavigateToEmailAuth,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Add Email Login", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    is com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState.Guest -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                    Column {
                                        Text("Guest Mode Active", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        Text("Your data is saved locally on this device.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                                    }
                                }
                            }
                            
                            Text(
                                text = "Sign in with Google to back up your receipts and sync them across all your devices.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            
                            Button(
                                onClick = { viewModel.signInWithGoogle(context) },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isAuthenticating,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSystemInDarkTheme()) Color(0xFF1F1F1F) else Color.White,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                shape = RoundedCornerShape(12.dp),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                            ) {
                                if (isAuthenticating) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                                } else {
                                    Icon(
                                        painterResource(R.drawable.ic_google),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = Color.Unspecified
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Sign in with Google to Back Up", fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = onNavigateToEmailAuth,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isAuthenticating,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Sign in with Email to Back Up", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState.Unauthenticated -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Sign in to sync your data across devices and keep your returns safe.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { viewModel.signInWithGoogle(context) },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isAuthenticating,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSystemInDarkTheme()) Color(0xFF1F1F1F) else Color.White,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                shape = RoundedCornerShape(12.dp),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                            ) {
                                if (isAuthenticating) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                                } else {
                                    Icon(
                                        painterResource(R.drawable.ic_google),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = Color.Unspecified
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Sign in with Google to Back Up", fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = onNavigateToEmailAuth,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isAuthenticating,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Sign in with Email to Back Up", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Premium Section
        val tierTitle = when (subscriptionTier) {
            com.davidkirsch.snapreturn.domain.model.SubscriptionTier.PRO -> "SnapReturn Pro"
            com.davidkirsch.snapreturn.domain.model.SubscriptionTier.PREMIUM -> "SnapReturn Premium"
            else -> "SnapReturn Premium"
        }
        SettingsCard(title = tierTitle) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPaywall = true },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isSubscribed) "Active ${subscriptionTier.name.lowercase().replaceFirstChar { it.uppercase() }} Subscription" else "Get Premium / Pro",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isSubscribed) "Tap to change your subscription tier." else "Unlock unlimited receipts and advanced tracking features.",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!isSubscribed) {
                        TextButton(onClick = { showPaywall = true }) {
                            Text("Upgrade", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Premium",
                            tint = if (subscriptionTier == com.davidkirsch.snapreturn.domain.model.SubscriptionTier.PRO) Color(0xFF6366F1) else Color(0xFFFACC15), // Indigo for Pro, Gold for Premium
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                
                if (isSubscribed) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Manage or cancel in Play Store",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable {
                            try {
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")
                                )
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                android.widget.Toast.makeText(context, "Could not open Play Store", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }

        // Calendar Sync Section
        SettingsCard(title = "Calendar Integration") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Automatically add return deadlines to your personal calendar.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        if (emptyStateViewModel.hasCalendarPermissions()) {
                            emptyStateViewModel.syncMissingCalendarEvents(force = true)
                        } else {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Sync Now", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        // Notification Settings
        SettingsCard(title = "Reminders") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enable Notifications", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Text("Receive alerts before return deadlines", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = remindersEnabled,
                    onCheckedChange = { viewModel.toggleReminders(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }

            if (remindersEnabled) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Days Before Deadline", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                        
                        // Dynamic Chip/Badge displaying selected value
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.padding(bottom = 4.dp)
                        ) {
                            Text(
                                text = "$remindersDaysBefore ${if (remindersDaysBefore == 1) "Day" else "Days"}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Slider(
                        value = remindersDaysBefore.toFloat(),
                        onValueChange = { viewModel.setRemindersDaysBefore(it.toInt()) },
                        valueRange = 3f..14f,
                        steps = 13,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                        )
                    )
                }
                
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTimePicker = true }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Reminder Time", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = remember(reminderHour, reminderMinute) {
                                val hour = if (reminderHour % 12 == 0) 12 else reminderHour % 12
                                val amPm = if (reminderHour < 12) "AM" else "PM"
                                String.format(java.util.Locale.US, "%d:%02d %s", hour, reminderMinute, amPm)
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text("Edit", fontSize = 14.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
        }

        // No longer using this - For now
//        // Priority Thresholds
//        SettingsCard(title = "Priority Thresholds") {
//            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
//                Text("Define your priority levels based on item price.", fontSize = 12.sp, color = TextMutedGrey)
//                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
//                    Column(modifier = Modifier.weight(1f)) {
//                        Text("High (H) ≥", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextDarkGrey)
//                        Spacer(modifier = Modifier.height(4.dp))
//                        OutlinedTextField(
//                            value = highThresholdText,
//                            onValueChange = {
//                                highThresholdText = it
//                                it.toIntOrNull()?.let { amt -> viewModel.setPriorityHighThreshold(amt) }
//                            },
//                            prefix = { Text("$", color = DarkTeal, fontWeight = FontWeight.Bold) },
//                            modifier = Modifier.fillMaxWidth(),
//                            shape = RoundedCornerShape(12.dp),
//                            singleLine = true,
//                            colors = OutlinedTextFieldDefaults.colors(
//                                focusedBorderColor = DarkTeal,
//                                unfocusedBorderColor = Color.Black.copy(alpha = 0.1f),
//                                focusedContainerColor = Color.White,
//                                unfocusedContainerColor = Color.White
//                            )
//                        )
//                    }
//                    Column(modifier = Modifier.weight(1f)) {
//                        Text("Medium (M) ≥", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextDarkGrey)
//                        Spacer(modifier = Modifier.height(4.dp))
//                        OutlinedTextField(
//                            value = mediumThresholdText,
//                            onValueChange = {
//                                mediumThresholdText = it
//                                it.toIntOrNull()?.let { amt -> viewModel.setPriorityMediumThreshold(amt) }
//                            },
//                            prefix = { Text("$", color = DarkTeal, fontWeight = FontWeight.Bold) },
//                            modifier = Modifier.fillMaxWidth(),
//                            shape = RoundedCornerShape(12.dp),
//                            singleLine = true,
//                            colors = OutlinedTextFieldDefaults.colors(
//                                focusedBorderColor = DarkTeal,
//                                unfocusedBorderColor = Color.Black.copy(alpha = 0.1f),
//                                focusedContainerColor = Color.White,
//                                unfocusedContainerColor = Color.White
//                            )
//                        )
//                    }
//                }
//            }
//        }

        if (showTriggerButton) {
            SettingsCard(title = "Debug Tools") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { emptyStateViewModel.createTestWarrantyItem() }, 
                        modifier = Modifier.fillMaxWidth(), 
                        colors = ButtonDefaults.buttonColors(containerColor = DarkTeal),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("1. Create Test Warranty Item (30d)")
                    }
                    
                    Button(
                        onClick = { DeadlineReminderWorker.runOnceNow(context) }, 
                        modifier = Modifier.fillMaxWidth(), 
                        colors = ButtonDefaults.buttonColors(containerColor = DarkTeal),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("2. Trigger Test Notification")
                    }

                    Button(
                        onClick = { 
                            viewModel.resetOnboarding()
                            // Close app or suggest restart to see flow
                            android.widget.Toast.makeText(context, "Onboarding reset! Restart app to see flow.", android.widget.Toast.LENGTH_LONG).show()
                        }, 
                        modifier = Modifier.fillMaxWidth(), 
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Gray),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("3. Reset Onboarding Flag")
                    }
                    
                    Text(
                        "Tip: Create the item first, then trigger the notification to see the warranty alert.",
                        fontSize = 11.sp,
                        color = TextMutedGrey,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        // Help & Feedback Section
        SettingsCard(title = "Information & Directory") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = {
                        if (hasStorePolicyAccess) {
                            onNavigateToStorePolicies()
                        } else {
                            showRegwall = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Store Policy Directory", fontWeight = FontWeight.Bold)
                }
            }
        }

        SettingsCard(title = "Help & Feedback") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Encountered a bug or have a suggestion? We'd love to hear from you.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                OutlinedButton(
                    onClick = onNavigateToHelpFAQ,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Help & FAQ", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onNavigateToReportIssue,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Report an Issue", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                            data = android.net.Uri.parse("mailto:")
                            putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf("DavidKirschllc@gmail.com"))
                            putExtra(android.content.Intent.EXTRA_SUBJECT, "Contacting you via SnapReturn ")
                        }
                        try {
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            android.widget.Toast.makeText(context, "No email client found", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Contact Developer", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Tip Jar Section
        TipJarSection(
            products = products,
            onTipSelected = { productId ->
                val product = products.find { it.productId == productId }
                val activity = context.findActivity()
                if (product != null && activity != null) {
                    billingRepository.launchBillingFlow(activity, product)
                } else if (product == null) {
                    android.widget.Toast.makeText(context, "Tip product not found", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    android.widget.Toast.makeText(context, "Activity not available", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        )


        // Delete Account Section
        if (authState is com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState.Authenticated) {
            SettingsCard(title = "Privacy") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Permanently delete your account and all scanned receipts from our servers. This action cannot be undone.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { viewModel.showDeleteConfirmation() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB91C1C)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB91C1C).copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Delete My Account & Data", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // App Info
        SettingsCard(title = "App Info") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Version", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                Text(appVersion, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }


        Spacer(modifier = Modifier.height(24.dp))

        // Credits
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Crafted with ❤️ in New York City by:", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("David Kirsch", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.height(90.dp))
    }

    if (showRegwall) {
        RegwallBottomSheet(
            onDismiss = { showRegwall = false },
            onCreateAccountClick = {
                showRegwall = false
                onNavigateToEmailAuth()
            },
            onSubscribeClick = {
                showRegwall = false
                showPaywall = true
            }
        )
    }

    if (showPaywall) {
        val activity = context.findActivity()
        if (activity != null) {
            PaywallBottomSheet(
                onDismiss = { showPaywall = false },
                billingRepository = billingRepository,
                activity = activity,
                currentTier = subscriptionTier
            )
        }
    }

    if (showMergeDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.onCancelMerge() },
            title = { Text("Merge Guest Receipts?") },
            text = { 
                Text("You have receipts scanned as a guest. Would you like to merge them into ${pendingMergeEmail ?: "your Google account"} or keep them separate?") 
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onConfirmMerge() },
                    colors = ButtonDefaults.buttonColors(containerColor = DarkTeal)
                ) {
                    Text("Merge Receipts")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onKeepSeparate() }) {
                    Text("Keep Separate", color = TextMutedGrey)
                }
            },
            containerColor = Color.White
        )
    }

    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { viewModel.hideDeleteConfirmation() },
            title = { Text("Delete Account & Data?", color = Color(0xFFB91C1C)) },
            text = { 
                Text("This will permanently remove all your scanned receipts from our cloud servers and delete your account. This action is irreversible.") 
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteAccount() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C))
                ) {
                    Text("Delete Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.hideDeleteConfirmation() }) {
                    Text("Cancel", color = TextMutedGrey)
                }
            },
            containerColor = Color.White
        )
    }

    if (showThankYouDialog) {
        AlertDialog(
            onDismissRequest = { showThankYouDialog = false },
            title = { 
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("❤️ You're Awesome!", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = DarkTeal)
                }
            },
            text = {
                val message = when (tippedProductId) {
                    "tip_small" -> "Thank you so much for the coffee! It really helps keep the coding sessions going."
                    "tip_medium" -> "Wow, thank you for the lunch! I really appreciate your generous support."
                    "tip_large" -> "You're a legend! Thank you for fueling a full coding session. Your support means everything."
                    else -> "Thank you so much for your support! It means a lot to me as an independent developer."
                }
                Text(
                    text = message,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = 15.sp,
                    color = TextDarkGrey
                )
            },
            confirmButton = {
                Button(
                    onClick = { showThankYouDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkTeal),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("You're welcome!", fontWeight = FontWeight.Bold)
                }
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(24.dp)
        )
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(initialHour = reminderHour, initialMinute = reminderMinute)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = Color.White,
            tonalElevation = 0.dp,
            confirmButton = { TextButton(onClick = { viewModel.setReminderTime(timePickerState.hour, timePickerState.minute); showTimePicker = false }) { Text("OK", color = DarkTeal) } },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel", color = TextMutedGrey) } },
            text = { Column(horizontalAlignment = Alignment.CenterHorizontally) { TimePicker(state = timePickerState) } }
        )
    }
}

@Composable
fun TipJarSection(
    products: List<com.android.billingclient.api.ProductDetails>,
    onTipSelected: (String) -> Unit
) {
    val tipProducts = remember(products) {
        products.filter { it.productId.startsWith("tip_") }
            .sortedBy {
                when (it.productId) {
                    "tip_small" -> 1
                    "tip_medium" -> 2
                    "tip_large" -> 3
                    else -> 4
                }
            }
    }

    if (tipProducts.isEmpty()) return

    SettingsCard(title = "Fuel the Code ⚡") {
        Text(
            text = "Enjoying SnapReturn? Buy the developer a snack to keep late-night development sessions going. Thank you for your support!",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            tipProducts.forEach { product ->
                val price = product.oneTimePurchaseOfferDetails?.formattedPrice ?: "???"
                val label = when (product.productId) {
                    "tip_small" -> "Buy the developer coffee ☕️"
                    "tip_medium" -> "Buy the developer lunch 🥙"
                    "tip_large" -> "Fuel a coding session 💻"
                    else -> "Support the project"
                }

                OutlinedButton(
                    onClick = { onTipSelected(product.productId) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = price,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title, 
            fontSize = 14.sp, 
            fontWeight = FontWeight.Bold, 
            color = MaterialTheme.colorScheme.onSurfaceVariant, 
            modifier = Modifier.padding(start = 4.dp)
        )
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp), content = content)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

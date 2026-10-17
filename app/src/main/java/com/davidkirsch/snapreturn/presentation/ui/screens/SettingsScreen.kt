package com.davidkirsch.snapreturn.presentation.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.core.net.toUri
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import java.io.File
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.davidkirsch.snapreturn.data.model.LocationCodeManager
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.BuildConfig
import com.davidkirsch.snapreturn.R
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import com.davidkirsch.snapreturn.presentation.ui.components.PaywallBottomSheet
import com.davidkirsch.snapreturn.presentation.ui.components.RegwallBottomSheet
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmptyStateViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SettingsViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState
import com.davidkirsch.snapreturn.presentation.utils.DeadlineReminderWorker
import com.davidkirsch.snapreturn.presentation.utils.ShakeDetector
import com.davidkirsch.snapreturn.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    emptyStateViewModel: EmptyStateViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    billingViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    onNavigateToEmailAuth: () -> Unit = {},
    onNavigateToReportIssue: () -> Unit = {},
    onNavigateToAssistant: () -> Unit = {},
    onNavigateToHelpFAQ: () -> Unit = {},
    onNavigateToStorePolicies: () -> Unit = {},
    onNavigateToMeetTheCreator: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    onLoginSuccess: () -> Unit = {}
) {
    val context = LocalContext.current
    val billingRepository = billingViewModel.billingRepository
    val isSubscribed by billingRepository.isSubscribed.collectAsState()
    val subscriptionTier by billingRepository.subscriptionTier.collectAsState()
    val products by billingRepository.products.collectAsState()

    val authState by viewModel.authState.collectAsState()
    val isSignedIn = authState is UserAuthState.Authenticated
    val userEmail = (authState as? UserAuthState.Authenticated)?.user?.email
    val hasStorePolicyAccess = isSignedIn || isSubscribed

    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
    val currentUserId = remember(authState) {
        when (val state = authState) {
            is UserAuthState.Authenticated -> state.user.uid
            is UserAuthState.Guest -> state.user.uid
            UserAuthState.Unauthenticated -> null
        }
    }

    var showPaywall by remember { mutableStateOf(false) }
    var showRegwall by remember { mutableStateOf(false) }
    var showThankYouDialog by remember { mutableStateOf(false) }
    var tippedProductId by remember { mutableStateOf<String?>(null) }
    var isRestoringPurchases by remember { mutableStateOf(false) }
    val restorePurchasesScope = rememberCoroutineScope()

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

    val userLocationConfig by viewModel.userLocationConfig.collectAsState()
    var showCountryPicker by remember { mutableStateOf(false) }
    val userPostalCode by viewModel.userPostalCode.collectAsState()
    var showPostalCodeDialog by remember { mutableStateOf(false) }

    val remindersEnabled by viewModel.remindersEnabled.collectAsState()
    val calendarSyncEnabled by emptyStateViewModel.calendarSyncEnabled.collectAsState()
    val assistantChatEnabled by viewModel.assistantChatEnabled.collectAsState()
    val remindersDaysBefore by viewModel.remindersDaysBefore.collectAsState()
    val reminderHour by viewModel.reminderHour.collectAsState()
    val reminderMinute by viewModel.reminderMinute.collectAsState()

    val isAuthenticating by viewModel.isAuthenticating.collectAsState()

    val showMergeDialog by viewModel.showMergeDialog.collectAsState()
    val pendingMergeEmail by viewModel.pendingMergeEmail.collectAsState()

    val showDeleteConfirmation by viewModel.showDeleteConfirmation.collectAsState()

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

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            emptyStateViewModel.syncMissingCalendarEvents(force = true)
        }
    }

    val profilePhotoUri by viewModel.profilePhotoUri.collectAsState()
    var showPhotoOptionsDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                val fileName = "profile_photo_${System.currentTimeMillis()}.jpg"
                val file = File(context.filesDir, fileName)
                
                context.filesDir.listFiles { _, name -> name.startsWith("profile_photo_") }?.forEach { oldFile ->
                    if (oldFile.absolutePath != file.absolutePath) {
                        oldFile.delete()
                    }
                }

                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                viewModel.setProfilePhotoUri(file.toUri().toString())
            } catch (e: Exception) {
                android.util.Log.e("SettingsScreen", "Failed to save profile photo", e)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 0. LIQUIDGLASS SETTINGS HERO BANNER
            SettingsHeaderBanner(
                userEmail = userEmail,
                isSignedIn = isSignedIn,
                isSubscribed = isSubscribed,
                subscriptionTier = subscriptionTier,
                remindersEnabled = remindersEnabled,
                remindersDaysBefore = remindersDaysBefore,
                profilePhotoUri = profilePhotoUri,
                onPhotoClick = {
                    if (profilePhotoUri.isNullOrEmpty()) {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    } else {
                        showPhotoOptionsDialog = true
                    }
                }
            )

            // 1. Account Section
            SettingsCard(title = "Account & Authentication") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (val state = authState) {
                        is UserAuthState.Authenticated -> {
                            val hasEmailProvider = remember(state.user) {
                                state.user.providerData.any { it.providerId == com.google.firebase.auth.EmailAuthProvider.PROVIDER_ID }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Signed in as",
                                        style = AppTextStyles.Caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = state.user.email ?: "User",
                                        style = AppTextStyles.TitleLabel,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                OutlinedButton(
                                    onClick = { viewModel.signOut() },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        Color(0xFFE11D48).copy(alpha = 0.4f)
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = Color(
                                            0xFFE11D48
                                        )
                                    )
                                ) {
                                    Text("Sign Out", style = AppTextStyles.TitleLabel)
                                }
                            }

                            if (!hasEmailProvider) {
                                OutlinedButton(
                                    onClick = onNavigateToEmailAuth,
                                    modifier = Modifier.fillMaxWidth().height(46.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                    )
                                ) {
                                    Icon(
                                        Icons.Default.Email,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Add Email Login Option", style = AppTextStyles.TitleLabel)
                                }
                            }
                        }

                        is UserAuthState.Guest, UserAuthState.Unauthenticated -> {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Sync,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Column {
                                            Text(
                                                "Guest Mode Active",
                                                style = AppTextStyles.TitleLabel,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                "Receipts are saved locally. Sign in to sync your data and protect against data loss.",
                                                style = AppTextStyles.Caption,
                                                color = MaterialTheme.colorScheme.onSurface.copy(
                                                    alpha = 0.8f
                                                )
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = { viewModel.signInWithGoogle(context) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    enabled = !isAuthenticating,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSystemInDarkTheme()) Color(0xFF1F1F1F) else Color.White,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                                    )
                                ) {
                                    if (isAuthenticating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        Icon(
                                            painterResource(R.drawable.ic_google),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = Color.Unspecified
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            "Sign in with Google to Back Up",
                                            style = AppTextStyles.TitleLabel
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = onNavigateToEmailAuth,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    enabled = !isAuthenticating,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                    )
                                ) {
                                    Icon(
                                        Icons.Default.Email,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        "Sign in with Email to Back Up",
                                        style = AppTextStyles.TitleLabel
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Subscription & Membership Section
            val tierTitle = when (subscriptionTier) {
                SubscriptionTier.PRO -> "SnapReturn Pro 🌟"
                SubscriptionTier.FREE -> "SnapReturn Membership"
            }
            SettingsCard(title = tierTitle) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPaywall = true },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSubscribed) "Active ${
                                    subscriptionTier.name.lowercase()
                                        .replaceFirstChar { it.uppercase() }
                                } Tier" else "Get SnapReturn Pro",
                                style = AppTextStyles.TitleLabel,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isSubscribed) "Tap to view your subscription." else "Track more items and get automated price drop alerts.",
                                style = AppTextStyles.Caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!isSubscribed) {
                            Button(
                                onClick = { showPaywall = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    "Upgrade",
                                    color = if (isSystemInDarkTheme()) Color.Black else Color.White,
                                    style = AppTextStyles.TitleLabel
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Pro",
                                tint = if (subscriptionTier == SubscriptionTier.PRO) Color(
                                    0xFF6366F1
                                ) else Color(0xFFFACC15),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Manual escape hatch for when Play's billing state and this app's local
                    // state disagree -- e.g. a purchase completed on Google's side but this
                    // device never got the chance to acknowledge it (lost connectivity right
                    // after buying). Re-queries Play directly and retries acknowledgement for
                    // anything still pending, so it's a real fix, not just a spinner.
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isRestoringPurchases) {
                                isRestoringPurchases = true
                                restorePurchasesScope.launch {
                                    val hasActiveSub = billingRepository.restorePurchases()
                                    isRestoringPurchases = false
                                    val message = if (hasActiveSub) {
                                        "Restored -- your subscription is active."
                                    } else {
                                        "No active subscription found for this Google account."
                                    }
                                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                                }
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Restore Purchases",
                            style = AppTextStyles.TitleLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isRestoringPurchases) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

//                if (isSubscribed) {
//                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
//                    Text(
//                        text = "Manage or cancel in Google Play Store ↗",
//                        fontSize = 11.sp,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant,
//                        modifier = Modifier.clickable {
//                            try {
//                                val intent = android.content.Intent(
//                                    android.content.Intent.ACTION_VIEW,
//                                    android.net.Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")
//                                )
//                                context.startActivity(intent)
//                            } catch (e: Exception) {
//                                android.widget.Toast.makeText(context, "Could not open Play Store", android.widget.Toast.LENGTH_SHORT).show()
//                            }
//                        }
//                    )
//                }
                }
            }

            // 3. Calendar Integration Section
            SettingsCard(title = "Calendar Integration") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Sync to Calendar",
                                style = AppTextStyles.TitleLabel,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Automatically sync return deadlines to your device's primary calendar.",
                                style = AppTextStyles.Caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = calendarSyncEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !emptyStateViewModel.hasCalendarPermissions()) {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_CALENDAR,
                                            Manifest.permission.WRITE_CALENDAR
                                        )
                                    )
                                }
                                emptyStateViewModel.setCalendarSyncEnabled(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }

                    if (calendarSyncEnabled) {
                        Button(
                            onClick = {
                                if (emptyStateViewModel.hasCalendarPermissions()) {
                                    emptyStateViewModel.syncMissingCalendarEvents(force = true)
                                } else {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_CALENDAR,
                                            Manifest.permission.WRITE_CALENDAR
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.Default.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (isSystemInDarkTheme()) Color.Black else Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Sync Calendar Now",
                                style = AppTextStyles.TitleLabel,
                                color = if (isSystemInDarkTheme()) Color.Black else Color.White
                            )
                        }
                    }
                }
            }

            // 4. Shopping Region & Currency Settings
            SettingsCard(title = "Shopping Region & Currency") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showCountryPicker = true },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Country / Region",
                            style = AppTextStyles.TitleLabel,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "${userLocationConfig.locationName} (${userLocationConfig.countryIsoCode}) • Currency: ${userLocationConfig.currencyCode} (${
                                CurrencyFormatter.getCurrencySymbol(
                                    userLocationConfig.currencyCode
                                )
                            })",
                            style = AppTextStyles.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "Change",
                        style = AppTextStyles.TitleLabel,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                )

                // Optional ZIP: lets price tracking find stores near the user (some stores,
                // like Home Depot, only list their prices for a specific area).
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPostalCodeDialog = true },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "ZIP / Postal Code",
                            style = AppTextStyles.TitleLabel,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            if (userPostalCode.isBlank()) "Optional • Helps find prices at stores near you"
                            else "$userPostalCode • Used to find prices at stores near you",
                            style = AppTextStyles.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        if (userPostalCode.isBlank()) "Add" else "Change",
                        style = AppTextStyles.TitleLabel,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 4b. Notification & Reminders Settings
            SettingsCard(title = "Reminders & Alerts") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Enable Notifications",
                                style = AppTextStyles.TitleLabel,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Receive push alerts before return deadlines expire",
                                style = AppTextStyles.Caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Reminder Lead Time",
                                    style = AppTextStyles.TitleLabel,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "$remindersDaysBefore ${if (remindersDaysBefore == 1) "Day Before" else "Days Before"}",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = AppTextStyles.TitleLabel,
                                        modifier = Modifier.padding(
                                            horizontal = 8.dp,
                                            vertical = 3.dp
                                        )
                                    )
                                }
                            }

                            Slider(
                                value = remindersDaysBefore.toFloat(),
                                onValueChange = { viewModel.setRemindersDaysBefore(it.toInt()) },
                                valueRange = 3f..14f,
                                steps = 11,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(
                                        alpha = 0.08f
                                    )
                                )
                            )

                            Text(
                                text = remember(remindersDaysBefore, reminderHour, reminderMinute) {
                                    val hour = if (reminderHour % 12 == 0) 12 else reminderHour % 12
                                    val amPm = if (reminderHour < 12) "AM" else "PM"
                                    String.format(
                                        Locale.US,
                                        "Begin daily notifications %d days before deadline at %d:%02d %s",
                                        remindersDaysBefore,
                                        hour,
                                        reminderMinute,
                                        amPm
                                    )
                                },
                                style = AppTextStyles.Caption,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTimePicker = true }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Daily Reminder Time",
                                    style = AppTextStyles.TitleLabel,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = remember(reminderHour, reminderMinute) {
                                        val hour =
                                            if (reminderHour % 12 == 0) 12 else reminderHour % 12
                                        val amPm = if (reminderHour < 12) "AM" else "PM"
                                        String.format(
                                            Locale.US,
                                            "%d:%02d %s",
                                            hour,
                                            reminderMinute,
                                            amPm
                                        )
                                    },
                                    style = AppTextStyles.TitleLabel,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            OutlinedButton(
                                onClick = { showTimePicker = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    "Edit Time",
                                    style = AppTextStyles.TitleLabel,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // 5. Store Policy Directory Section
            SettingsCard(title = "Store Policy Directory") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Look up return windows and policy terms for major retailers.",
                        style = AppTextStyles.Caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            if (hasStorePolicyAccess) {
                                onNavigateToStorePolicies()
                            } else {
                                showRegwall = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            Icons.Default.Storefront,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Explore Store Policies", style = AppTextStyles.TitleLabel)
                    }
                }
            }

            // 6. Help & Feedback Section
            SettingsCard(title = "Help & Support") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onNavigateToHelpFAQ,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Help & FAQ", style = AppTextStyles.TitleLabel)
                    }

                    if (assistantChatEnabled) {
                        OutlinedButton(
                            onClick = onNavigateToAssistant,
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Ask the Assistant", style = AppTextStyles.TitleLabel)
                        }
                    }

                    OutlinedButton(
                        onClick = onNavigateToReportIssue,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            Icons.Default.BugReport,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Report an Issue", style = AppTextStyles.TitleLabel)
                    }

//                OutlinedButton(
//                    onClick = {
//                        viewModel.preferenceManager.resetOnboarding()
//                        onReplayOnboarding()
//                    },
//                    modifier = Modifier.fillMaxWidth().height(44.dp),
//                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
//                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
//                    shape = RoundedCornerShape(14.dp)
//                ) {
//                    Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(16.dp))
//                    Spacer(modifier = Modifier.width(8.dp))
//                    Text("Replay App Onboarding Tour", fontWeight = FontWeight.Bold, fontSize = 13.sp)
//                }

                }
            }

            // About the Creator Section
            SettingsCard(title = "About the Creator") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Learn more about the story and vision behind SnapReturn.",
                        style = AppTextStyles.Caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onNavigateToMeetTheCreator,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Meet the Creator", style = AppTextStyles.TitleLabel)
                    }
                }
            }

            // 7. Debug Tools (In Debug Mode)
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
                                android.widget.Toast.makeText(
                                    context,
                                    "Onboarding reset! Restart app to see flow.",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Gray),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("3. Reset Onboarding Flag")
                        }
                    }
                }
            }

            // 8. Tip Jar Section
            TipJarSection(
                products = products,
                onTipSelected = { productId ->
                    val product = products.find { it.productId == productId }
                    val activity = context.findActivity()
                    if (product != null && activity != null) {
                        billingRepository.launchBillingFlow(activity, product)
                    } else if (product == null) {
                        android.widget.Toast.makeText(
                            context,
                            "Tip product not found",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Activity not available",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )

            // 9. Delete Account Section
            if (isSignedIn) {
                SettingsCard(title = "Privacy & Data") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Permanently delete your account and all scanned receipts from cloud servers.",
                            style = AppTextStyles.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { viewModel.showDeleteConfirmation() },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color(
                                    0xFFE11D48
                                )
                            ),
                            border = BorderStroke(1.dp, Color(0xFFE11D48).copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteForever,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Delete Account & Cloud Data",
                                style = AppTextStyles.TitleLabel
                            )
                        }
                    }
                }
            }

            // 10. App Info Section
            SettingsCard(title = "App Info") {
                // Hidden developer toggle: tap "Version" 7 times to mark this install as
                // internal, so its analytics are filtered out in GA4 (and 7 more to undo).
                val analyticsManager = androidx.hilt.navigation.compose.hiltViewModel<
                    com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel>().analyticsManager
                var versionTapCount by remember { mutableIntStateOf(0) }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                versionTapCount++
                                if (versionTapCount >= 7) {
                                    versionTapCount = 0
                                    val enabled = !analyticsManager.isInternalDeviceEnabled
                                    analyticsManager.setInternalDeviceEnabled(enabled)
                                    val deviceId = analyticsManager.deviceIdHash
                                    (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                                        ?.setPrimaryClip(android.content.ClipData.newPlainText("Device ID", deviceId))
                                    android.widget.Toast.makeText(
                                        context,
                                        (if (enabled) "Internal device ON: analytics from this device are excluded"
                                        else "Internal device OFF: analytics count normally") +
                                            "\nDevice ID $deviceId (copied)",
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Version",
                            style = AppTextStyles.TitleLabel,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = appVersion,
                                style = AppTextStyles.TitleLabel,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    currentUserId?.let { uid ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    clipboardManager.setText(
                                        androidx.compose.ui.text.AnnotatedString(
                                            uid
                                        )
                                    )
                                    android.widget.Toast.makeText(
                                        context,
                                        "Support ID copied to clipboard",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Support ID",
                                    style = AppTextStyles.TitleLabel,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Tap to copy for support reference",
                                    style = AppTextStyles.Caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (uid.length > 10) "${uid.take(10)}..." else uid,
                                    style = AppTextStyles.Caption,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy Support ID",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Credits Footer
            Column(
                modifier = Modifier
                    .clickable(onClick = onNavigateToMeetTheCreator)
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Crafted with ❤️ in New York City by",
                    style = AppTextStyles.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "David Kirsch",
                    style = AppTextStyles.TitleLabel,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(
                modifier = Modifier.height(
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 90.dp
                )
            )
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

        if (showPhotoOptionsDialog) {
            AlertDialog(
                shape = RoundedCornerShape(24.dp),
                onDismissRequest = { showPhotoOptionsDialog = false },
                title = { Text("Profile Photo", fontWeight = FontWeight.Bold) },
                text = { Text("Would you like to change your profile photo or remove it?") },
                confirmButton = {
                    Button(
                        onClick = {
                            showPhotoOptionsDialog = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Change Photo", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                showPhotoOptionsDialog = false
                                viewModel.removeProfilePhoto()
                            }
                        ) {
                            Text("Remove", color = Color(0xFFE11D48), fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { showPhotoOptionsDialog = false }) {
                            Text("Cancel")
                        }
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface
            )
        }

        if (showPaywall) {
            val activity = context.findActivity()
            if (activity != null) {
                PaywallBottomSheet(
                    source = "settings",
                    onDismiss = { showPaywall = false },
                    billingRepository = billingRepository,
                    activity = activity,
                    currentTier = subscriptionTier
                )
            }
        }

        if (showMergeDialog) {
            AlertDialog(
                shape = RoundedCornerShape(24.dp),
                onDismissRequest = { viewModel.onCancelMerge() },
                title = { Text("Merge Guest Receipts?", fontWeight = FontWeight.Bold) },
                text = {
                    Text("You have receipts scanned as a guest. Would you like to merge them into ${pendingMergeEmail ?: "your Google account"} or keep them separate?")
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.onConfirmMerge() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Merge Receipts", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.onKeepSeparate() }) {
                        Text("Keep Separate")
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface
            )
        }

        if (showDeleteConfirmation) {
            AlertDialog(
                shape = RoundedCornerShape(24.dp),
                onDismissRequest = { viewModel.hideDeleteConfirmation() },
                title = {
                    Text(
                        "Delete Account & Data?",
                        color = Color(0xFFE11D48),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text("This will permanently remove all your scanned receipts from our cloud servers and delete your account. This action is irreversible.")
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.deleteAccount() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Delete Everything", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.hideDeleteConfirmation() }) {
                        Text("Cancel")
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface
            )
        }

        if (showThankYouDialog) {
            AlertDialog(
                shape = RoundedCornerShape(24.dp),
                onDismissRequest = { showThankYouDialog = false },
                title = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "❤️ You're Awesome!",
                            style = AppTextStyles.ScreenHeader,
                            color = MaterialTheme.colorScheme.primary
                        )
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
                        style = AppTextStyles.Body,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { showThankYouDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("You're welcome!", fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface
            )
        }

        if (showTimePicker) {
            val timePickerState =
                rememberTimePickerState(initialHour = reminderHour, initialMinute = reminderMinute)
            AlertDialog(
                shape = RoundedCornerShape(24.dp),
                onDismissRequest = { showTimePicker = false },
                containerColor = MaterialTheme.colorScheme.surface,
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.setReminderTime(timePickerState.hour, timePickerState.minute)
                            showTimePicker = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showTimePicker = false }) {
                        Text("Cancel")
                    }
                },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TimePicker(state = timePickerState)
                    }
                }
            )
        }

        if (showPostalCodeDialog) {
            var draft by remember { mutableStateOf(userPostalCode) }
            AlertDialog(
                onDismissRequest = { showPostalCodeDialog = false },
                title = { Text("ZIP / Postal Code", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Some stores only show their prices for a specific area. Your ZIP code " +
                                "helps us check prices at stores near you when a receipt doesn't " +
                                "show the store's address. It's only used for price searches.",
                            style = AppTextStyles.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it.take(10) },
                            label = { Text("ZIP / postal code") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.updatePostalCode(draft)
                        showPostalCodeDialog = false
                    }) { Text("Save", fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    Row {
                        if (userPostalCode.isNotBlank()) {
                            TextButton(onClick = {
                                viewModel.updatePostalCode("")
                                showPostalCodeDialog = false
                            }) { Text("Remove") }
                        }
                        TextButton(onClick = { showPostalCodeDialog = false }) { Text("Cancel") }
                    }
                }
            )
        }

        if (showCountryPicker) {
            AlertDialog(
                shape = RoundedCornerShape(24.dp),
                onDismissRequest = { showCountryPicker = false },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("Select Shopping Country", fontWeight = FontWeight.Bold) },
                text = {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        items(LocationCodeManager.supportedLocations) { item ->
                            val isSelected = item.locationCode == userLocationConfig.locationCode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.updateLocationConfig(item)
                                        showCountryPicker = false
                                    }
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${item.locationName} (${item.countryIsoCode})",
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${item.locationName} (${item.countryIsoCode}) • Currency: ${item.currencyCode} (${
                                            CurrencyFormatter.getCurrencySymbol(
                                                item.currencyCode
                                            )
                                        })",
                                        style = AppTextStyles.Caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Text(
                                        "✓",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showCountryPicker = false }) {
                        Text("Close")
                    }
                }
            )
        }
        if (assistantChatEnabled) {

        // --- AI assistant chat bubble FAB (bottom-right) ---
        // Lets the user jump straight into the assistant chat from anywhere in Settings.
        FloatingActionButton(
            onClick = onNavigateToAssistant,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 20.dp,
                    // Clear the translucent floating bottom nav bar (custom cradle shape,
                    // ~98.dp tall including its top spacer for the center scan button) plus
                    // the system nav bar inset, same pattern used elsewhere in HomeScreen's
                    // tabs for content that needs to sit above that bar.
                    bottom = WindowInsets.navigationBars.asPaddingValues()
                        .calculateBottomPadding() + 110.dp
                ),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White
        ) {
            Icon(
                Icons.Default.AutoAwesome,
                contentDescription = "Ask the SnapReturn Assistant"
            )
        }
    }
    }
}

@Composable
fun SettingsHeaderBanner(
    userEmail: String?,
    isSignedIn: Boolean,
    isSubscribed: Boolean,
    subscriptionTier: SubscriptionTier,
    remindersEnabled: Boolean,
    remindersDaysBefore: Int,
    profilePhotoUri: String?,
    onPhotoClick: () -> Unit
) {
    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            TealPrimary,
            DarkTeal,
            Color(0xFF0F3A40)
        )
    )

    val tierLabel = when {
        isSubscribed -> "Pro Member 🌟"
        isSignedIn -> "Free Member 👤"
        else -> "Guest Account 🪪"
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = DarkTeal,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .background(gradientBrush)
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ACCOUNT & PREFERENCES",
                            style = AppTextStyles.TitleLabel,
                            color = MintAccent,
                            letterSpacing = 1.2.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tierLabel,
                            style = AppTextStyles.ScreenHeader,
                            color = Color.White
                        )
                        Text(
                            text = if (isSignedIn) (userEmail ?: "Signed In") else "Sign in to back up receipts to cloud",
                            style = AppTextStyles.Caption,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Box(
                        modifier = Modifier.size(100.dp)
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.15f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { onPhotoClick() }
                        ) {
                            if (!profilePhotoUri.isNullOrEmpty()) {
                                AsyncImage(
                                    model = profilePhotoUri,
                                    contentDescription = "Profile photo",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = "Default profile avatar",
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(72.dp)
                                    )
                                }
                            }
                        }

                        // Small camera badge overlapping the avatar's bottom-right
                        // edge, signaling the avatar itself is tappable to change
                        // the photo -- replaces the old bottom "Edit" strip.
                        Surface(
                            color = MintAccent,
                            shape = CircleShape,
                            border = BorderStroke(2.dp, DarkTeal),
                            modifier = Modifier
                                .size(32.dp)
                                .align(Alignment.BottomEnd)
                                .clickable { onPhotoClick() }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = "Change profile photo",
                                    tint = DarkTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 5.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
                        ) {
                            Text(if (isSignedIn) "✅" else "📂", fontSize = 11.sp)
                            Text(
                                text = if (isSignedIn) "Cloud Sync" else "Local Only",
                                style = AppTextStyles.TitleLabel,
                                color = Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 5.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
                        ) {
                            Text("🔔", fontSize = 11.sp)
                            Text(
                                text = if (remindersEnabled) "$remindersDaysBefore Days" else "Off",
                                style = AppTextStyles.TitleLabel,
                                color = Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 5.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
                        ) {
                            Text(if (isSubscribed) "⭐" else "🔓", fontSize = 11.sp)
                            Text(
                                text = if (isSubscribed) subscriptionTier.name else "Free",
                                style = AppTextStyles.TitleLabel,
                                color = Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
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
            style = AppTextStyles.Caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tipProducts.forEach { product ->
                val price = product.oneTimePurchaseOfferDetails?.formattedPrice ?: "???"
                val label = when (product.productId) {
                    "tip_small" -> "Buy developer coffee ☕️"
                    "tip_medium" -> "Buy developer lunch 🥙"
                    "tip_large" -> "Fuel coding session 💻"
                    else -> "Support project"
                }

                OutlinedButton(
                    onClick = { onTipSelected(product.productId) },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = AppTextStyles.TitleLabel,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = price,
                                style = AppTextStyles.TitleLabel,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title.uppercase(),
            style = AppTextStyles.TitleLabel,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            shadowElevation = 2.dp,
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

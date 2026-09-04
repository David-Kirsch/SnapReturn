package com.davidkirsch.snapreturn.presentation.ui.screens

import android.app.Activity
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import com.davidkirsch.snapreturn.presentation.ui.components.PaywallBottomSheet
import com.davidkirsch.snapreturn.presentation.ui.screens.scan.*
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanState
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanViewModel
import com.davidkirsch.snapreturn.ui.theme.*
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_JPEG
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_FULL
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult

@Composable
fun ScanScreen(
    onReceiptScanned: (Receipt) -> Unit = { Log.d("ScanScreen", "Default onReceiptScanned called") },
    onBack: () -> Unit = { Log.d("ScanScreen", "Default onBack called") },
    autoOpenGallery: Boolean = false,
    onGalleryOpened: () -> Unit = {},
    billingRepository: BillingRepository = androidx.hilt.navigation.compose.hiltViewModel<com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel>().billingRepository,
    emptyStateViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmptyStateViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val context = LocalContext.current
    val viewModel: ScanViewModel = hiltViewModel()
    val scanState by viewModel.scanState.collectAsState()

    val isSubscribed by billingRepository.isSubscribed.collectAsState()
    val subscriptionTier by billingRepository.subscriptionTier.collectAsState()
    val activeReturnItemsCount by emptyStateViewModel.activeReturnItemsCount.collectAsState()

    var showPaywall by remember { mutableStateOf(false) }
    var showLimitReachedPaywall by remember { mutableStateOf(false) }
    var showActiveLimitDialog by remember { mutableStateOf(false) }

    // Start billing connection on entry
    LaunchedEffect(Unit) {
        billingRepository.startConnection()
    }

    // 1. Configure the Document Scanner (Camera Only path)
    val options = remember {
        GmsDocumentScannerOptions.Builder()
            .setScannerMode(SCANNER_MODE_FULL)
            .setResultFormats(RESULT_FORMAT_JPEG)
            .setGalleryImportAllowed(false)
            .setPageLimit(5) // Allow up to 5 pages for long receipts
            .build()
    }
    val scanner = remember { GmsDocumentScanning.getClient(options) }

    // 2. Setup the Result Launchers
    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanningResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pages = scanningResult?.pages ?: emptyList()

            if (pages.isNotEmpty()) {
                val bitmaps = pages.mapNotNull { page ->
                    try {
                        context.contentResolver.openInputStream(page.imageUri)?.use { inputStream ->
                            android.graphics.BitmapFactory.decodeStream(inputStream)
                        }
                    } catch (e: Exception) {
                        Log.e("ScanScreen", "Failed to load scanned page", e)
                        null
                    }
                }

                if (bitmaps.isNotEmpty()) {
                    viewModel.processImages(bitmaps)
                }
            }
        } else if (scanState is ScanState.Idle || scanState is ScanState.CameraReady) {
            // Only go back if we haven't started processing an image
            onBack()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                val bitmap = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    android.graphics.BitmapFactory.decodeStream(inputStream)
                }
                if (bitmap != null) {
                    viewModel.processImages(listOf(bitmap))
                }
            } catch (e: Exception) {
                Log.e("ScanScreen", "Failed to load gallery image", e)
            }
        } else if (scanState is ScanState.Idle || scanState is ScanState.CameraReady) {
            // Only go back if we haven't started processing an image
            onBack()
        }
    }

    val launchScanner: () -> Unit = {
        scanner.getStartScanIntent(context as Activity)
            .addOnSuccessListener { intentSender ->
                scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener { e ->
                Log.e("ScanScreen", "Failed to start scanner", e)
                viewModel.setError("Scanner unavailable. Please try again.")
            }
    }

    val launchGallery: () -> Unit = {
        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    // 3. Trigger Logic
    LaunchedEffect(autoOpenGallery) {
        if (autoOpenGallery) {
            // Force a reset before auto-opening gallery to fix "overlapping items" bug
            viewModel.reset()
            launchGallery()
            onGalleryOpened()
        }
    }

    // Reset when entering the Scan tab normally to ensure clean state
    LaunchedEffect(Unit) {
        if (!autoOpenGallery) {
            viewModel.reset()
        }
    }

    // 4. Success Hand-off
    LaunchedEffect(scanState) {
        if (scanState is ScanState.ScanSuccess) {
            val receipt = (scanState as ScanState.ScanSuccess).receipt
            // If premium or it's their first item, just finish
            onReceiptScanned(receipt)
            viewModel.reset()
        }
    }

    BackHandler {
        if (scanState is ScanState.SelectItems) {
            viewModel.reset()
        } else {
            onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when (scanState) {
            is ScanState.Idle, is ScanState.CameraReady -> {
                ScanChoiceScreen(
                    onCameraClick = launchScanner,
                    onGalleryClick = launchGallery,
                    activeReturnItemsCount = activeReturnItemsCount,
                    isSubscribed = isSubscribed,
                    subscriptionTier = subscriptionTier
                )
            }
            is ScanState.SelectItems -> {
                ItemSelectionScreen(
                    receipt = (scanState as ScanState.SelectItems).receipt,
                    onConfirm = { selectedItems, merchantName, purchaseDate ->
                        val maxLimit = if (isSubscribed) 10 else 1
                        if (activeReturnItemsCount + selectedItems.size > maxLimit) {
                            if (!isSubscribed) {
                                showLimitReachedPaywall = true
                            } else {
                                showActiveLimitDialog = true
                            }
                        } else {
                            viewModel.confirmItemSelection(selectedItems, merchantName, purchaseDate)
                        }
                    },
                    onCancel = {
                        viewModel.reset()
                        onBack()
                    },
                    isSubscribed = isSubscribed,
                    currentActiveCount = activeReturnItemsCount
                )
            }
            is ScanState.SavingItems, is ScanState.ProcessingImage,
            is ScanState.ExtractingText, is ScanState.ParsingReceipt -> {
                ScanProcessingView(scanState = scanState)
            }
            is ScanState.ScanError -> {
                ScanErrorView(
                    error = (scanState as ScanState.ScanError).message,
                    onRetry = {
                        viewModel.reset()
                        launchScanner()
                    },
                    onGallery = {
                        viewModel.reset()
                        launchGallery()
                    },
                    onBack = onBack
                )
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
            }
        }

        if (showPaywall || showLimitReachedPaywall) {
            PaywallBottomSheet(
                onDismiss = {
                    showPaywall = false
                    showLimitReachedPaywall = false
                },
                billingRepository = billingRepository,
                activity = context as Activity,
                currentTier = subscriptionTier
            )
        }

        if (showActiveLimitDialog) {
            com.davidkirsch.snapreturn.presentation.ui.components.ActiveReturnLimitDialog(
                onDismiss = { showActiveLimitDialog = false },
                maxLimit = 10
            )
        }
    }
}

@Composable
fun ScanChoiceScreen(
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    activeReturnItemsCount: Int,
    isSubscribed: Boolean = false,
    subscriptionTier: SubscriptionTier = SubscriptionTier.FREE
) {
    val hitLimit = activeReturnItemsCount > 9

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. LIQUIDGLASS SCANNER HERO HEADER
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = DarkTeal,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                TealPrimary,
                                DarkTeal,
                                Color(0xFF0F3A40)
                            )
                        )
                    )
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
                                text = "SMART RECEIPT SCANNER 📸",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MintAccent,
                                letterSpacing = 1.2.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "AI Receipt Scanner",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "AI-powered receipt analysis for automatic item tracking & warranty protection",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }

                        Surface(
                            color = Color.White.copy(alpha = 0.15f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.4f)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("🧾", fontSize = 22.sp)
                            }
                        }
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(if (isSubscribed) "⭐" else "📊", fontSize = 12.sp)
                                Text(
                                    text = if (isSubscribed) if (subscriptionTier == SubscriptionTier.PRO ) "Pro Tracking Capacity" else "Premium Tracking Capacity" else "Free Tracking Capacity",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }

                            Text(
                                text = if (isSubscribed) "$activeReturnItemsCount / 10 Used" else "$activeReturnItemsCount / 1 Used",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MintAccent
                            )
                        }
                    }
                }
            }
        }

        if (hitLimit) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFE11D48).copy(alpha = 0.12f),
                border = BorderStroke(1.dp, Color(0xFFE11D48).copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFE11D48), modifier = Modifier.size(24.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Active Tracking Limit Reached", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFE11D48))
                        Text("You can track up to 10 active return items at a time.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // 2. SCANNING METHOD CARDS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ScanOptionCard(
                title = "Camera Scanner",
                subtitle = "Auto-document capture",
                badgeText = "CAMERA",
                ctaText = "Launch Camera",
                icon = Icons.Default.CameraAlt,
                onClick = if (hitLimit) ({}) else onCameraClick,
                isPrimary = true,
                disabled = hitLimit,
                modifier = Modifier.weight(1f)
            )

            ScanOptionCard(
                title = "Photo Library",
                subtitle = "Select stored receipt photo",
                badgeText = "GALLERY",
                ctaText = "Choose Image",
                icon = Icons.Default.PhotoLibrary,
                onClick = if (hitLimit) ({}) else onGalleryClick,
                isPrimary = false,
                disabled = hitLimit,
                modifier = Modifier.weight(1f)
            )
        }

        // 3. SCANNING BEST PRACTICES TIP CARD
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "BEST SCANNING PRACTICES",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.8.sp
                    )
                }

                Text(
                    text = "Ensure good lighting and hold steady directly over the receipt. Flat, uncrumpled receipts with visible store names and dates process fastest.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(80.dp))
    }
}

@Composable
fun ScanOptionCard(
    title: String,
    subtitle: String,
    badgeText: String,
    ctaText: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    disabled: Boolean = false
) {
    Surface(
        onClick = { if (!disabled) onClick() },
        enabled = !disabled,
        shape = RoundedCornerShape(24.dp),
        color = if (disabled) {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
//        } else if (isPrimary) {
//            MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            1.dp,
            if (disabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
//            else if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
        ),
        shadowElevation = if (disabled) 0.dp else 2.dp,
        modifier = modifier.height(210.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (disabled) Color.Gray.copy(alpha = 0.1f)
                    else if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = if (disabled) Color.Gray
                            else if (isPrimary) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (disabled) Color.Gray.copy(alpha = 0.1f)
                    else if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (disabled) Color.Gray
                        else if (isPrimary) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (disabled) Color.Gray else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (disabled) Color.Gray.copy(alpha = 0.12f)
                else if (isPrimary) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ctaText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (disabled) Color.Gray
                        else if (isPrimary) (if (isSystemInDarkTheme()) Color.Black else Color.White)
                        else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

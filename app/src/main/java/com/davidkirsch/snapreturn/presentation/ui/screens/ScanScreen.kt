package com.davidkirsch.snapreturn.presentation.ui.screens

import android.app.Activity
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_JPEG
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_FULL
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.presentation.ui.components.PaywallBottomSheet
import com.davidkirsch.snapreturn.presentation.ui.screens.scan.*
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanState
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanViewModel
import com.davidkirsch.snapreturn.ui.theme.DarkTeal
import com.davidkirsch.snapreturn.ui.theme.LightCanvas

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
    val tasks by emptyStateViewModel.tasks.collectAsState()
    val activeReturnItemsCount by emptyStateViewModel.activeReturnItemsCount.collectAsState()
    
    var showPaywall by remember { mutableStateOf(false) }
    var showLimitReachedPaywall by remember { mutableStateOf(false) }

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
                    activeReturnItemsCount = activeReturnItemsCount
                )
            }
            is ScanState.SelectItems -> {
                ItemSelectionScreen(
                    receipt = (scanState as ScanState.SelectItems).receipt,
                    onConfirm = { selectedItems, merchantName, purchaseDate ->
                        if (!isSubscribed && tasks.isNotEmpty()) {
                            // If free user already has 1+ items, block and show paywall
                            showLimitReachedPaywall = true
                        } else if (activeReturnItemsCount + selectedItems.size > 10) {
                            // This case should be handled by button disabling in ItemSelectionScreen,
                            // but we check again here for safety.
                            viewModel.setError("Limit Reached: You can only track 10 active items.")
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
                    // If we were showing the success paywall, navigation already happened or should happen
                },
                billingRepository = billingRepository,
                activity = context as Activity,
                currentTier = subscriptionTier
            )
        }
    }
}

@Composable
fun ScanChoiceScreen(
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    activeReturnItemsCount: Int
) {
    val hitLimit = activeReturnItemsCount > 9
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = if (hitLimit) "Limit Reached" else "Capture Receipt",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = if (hitLimit) Color.Red else MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (hitLimit) "You can only track 10 active items." else "Choose a method to scan your receipt and track your return deadline.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 40.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ScanOptionCard(
                title = "Camera",
                subtitle = "Auto-Scan",
                icon = Icons.Default.CameraAlt,
                onClick = if (hitLimit) ({}) else onCameraClick,
                modifier = Modifier.weight(1f),
                containerColor = if (hitLimit) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary,
                contentColor = if (hitLimit) MaterialTheme.colorScheme.onSurface else Color.Black
            )
            ScanOptionCard(
                title = "Gallery",
                subtitle = "Upload Image",
                icon = Icons.Default.PhotoLibrary,
                onClick = if (hitLimit) ({}) else onGalleryClick,
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ScanOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.White,
    contentColor: Color = Color.White
) {
    Card(
        onClick = onClick,
        modifier = modifier
            .height(180.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = if (containerColor != MaterialTheme.colorScheme.primary) MaterialTheme.colorScheme.primary else Color.Black
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = contentColor.copy(alpha = 0.7f)
            )
        }
    }
}

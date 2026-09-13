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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.presentation.ui.components.LeaveItemSelectionDialog
import com.davidkirsch.snapreturn.presentation.ui.components.PaywallBottomSheet
import com.davidkirsch.snapreturn.presentation.ui.screens.scan.*
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanState
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanViewModel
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
    val maxActiveLimit by emptyStateViewModel.maxActiveItemsLimit.collectAsState()

    var showPaywall by remember { mutableStateOf(false) }
    var showLimitReachedPaywall by remember { mutableStateOf(false) }
    var showActiveLimitDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }

    // Start billing connection on entry
    LaunchedEffect(Unit) {
        billingRepository.startConnection()
    }

    // 1. Configure the Document Scanner (with embedded photo picker enabled)
    val options = remember {
        GmsDocumentScannerOptions.Builder()
            .setScannerMode(SCANNER_MODE_FULL)
            .setResultFormats(RESULT_FORMAT_JPEG)
            .setGalleryImportAllowed(true)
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
            // Return to previous tab if scanner is dismissed without picking or capturing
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
    var hasAutoLaunched by remember { mutableStateOf(false) }

    LaunchedEffect(autoOpenGallery) {
        if (autoOpenGallery) {
            viewModel.reset()
            launchGallery()
            onGalleryOpened()
        }
    }

    // Auto-launch the document scanner immediately when entering the Scan tab
    LaunchedEffect(Unit) {
        if (!autoOpenGallery) {
            viewModel.reset()
            if (!hasAutoLaunched) {
                hasAutoLaunched = true
                launchScanner()
            }
        }
    }

    // 4. Success Hand-off
    LaunchedEffect(scanState) {
        if (scanState is ScanState.ScanSuccess) {
            val receipt = (scanState as ScanState.ScanSuccess).receipt
            onReceiptScanned(receipt)
            viewModel.reset()
        }
    }

    BackHandler {
        if (scanState is ScanState.SelectItems) {
            showLeaveDialog = true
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
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
            }
            is ScanState.SelectItems -> {
                ItemSelectionScreen(
                    receipt = (scanState as ScanState.SelectItems).receipt,
                    onConfirm = { selectedItems, merchantName, purchaseDate ->
                        if (activeReturnItemsCount + selectedItems.size > maxActiveLimit) {
                            if (!isSubscribed) {
                                showLimitReachedPaywall = true
                            } else {
                                showActiveLimitDialog = true
                            }
                        } else if (!isSubscribed) {
                            val activity = context as? Activity
                            val saveAction = {
                                viewModel.confirmItemSelection(selectedItems, merchantName, purchaseDate)
                            }
                            val cancelAction = {
                                // User backed out of video ad before completing it: do NOT add items to list
                                viewModel.cancelItemSelection()
                            }
                            if (activity != null && viewModel.rewardedAdManager.isAdLoaded()) {
                                viewModel.rewardedAdManager.showRewardedAd(
                                    activity = activity,
                                    onRewardEarned = saveAction,
                                    onAdDismissed = cancelAction
                                )
                            } else {
                                saveAction()
                            }
                        } else {
                            viewModel.confirmItemSelection(selectedItems, merchantName, purchaseDate)
                        }
                    },
                    onCancel = {
                        showLeaveDialog = true
                    },
                    isSubscribed = isSubscribed,
                    currentActiveCount = activeReturnItemsCount,
                    maxActiveItems = maxActiveLimit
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
                maxLimit = maxActiveLimit
            )
        }

        if (showLeaveDialog) {
            LeaveItemSelectionDialog(
                onConfirmLeave = {
                    showLeaveDialog = false
                    viewModel.reset()
                    onBack()
                },
                onDismiss = {
                    showLeaveDialog = false
                }
            )
        }
    }
}

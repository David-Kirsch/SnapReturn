package com.davidkirsch.snapreturn.presentation.ui.screens

import android.app.Activity
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.davidkirsch.snapreturn.ui.theme.AppTextStyles
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable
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

    // rememberSaveable so an open dialog survives a configuration change (e.g. rotation).
    var showPaywall by rememberSaveable { mutableStateOf(false) }
    var showLimitReachedPaywall by rememberSaveable { mutableStateOf(false) }
    var showActiveLimitDialog by rememberSaveable { mutableStateOf(false) }
    var showLeaveDialog by rememberSaveable { mutableStateOf(false) }
    var showScanOptInDialog by rememberSaveable { mutableStateOf(false) }
    var showLongReceiptTip by rememberSaveable { mutableStateOf(false) }
    var pendingSelection by remember {
        mutableStateOf<Triple<List<com.davidkirsch.snapreturn.domain.model.ReceiptItem>, String, java.time.LocalDate>?>(null)
    }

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
                    viewModel.processImages(bitmaps, ScanViewModel.METHOD_CAMERA)
                }
            }
        } else if (scanState is ScanState.Idle || scanState is ScanState.CameraReady) {
            // Return to previous tab if scanner is dismissed without picking or capturing
            viewModel.onScanCanceled(ScanViewModel.METHOD_CAMERA)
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
                    viewModel.processImages(listOf(bitmap), ScanViewModel.METHOD_GALLERY)
                }
            } catch (e: Exception) {
                Log.e("ScanScreen", "Failed to load gallery image", e)
            }
        } else if (scanState is ScanState.Idle || scanState is ScanState.CameraReady) {
            viewModel.onScanCanceled(ScanViewModel.METHOD_GALLERY)
            onBack()
        }
    }

    val launchScanner: () -> Unit = {
        scanner.getStartScanIntent(context as Activity)
            .addOnSuccessListener { intentSender ->
                viewModel.onScanLaunched(ScanViewModel.METHOD_CAMERA)
                scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener { e ->
                Log.e("ScanScreen", "Failed to start scanner", e)
                viewModel.setError("Scanner unavailable. Please try again.")
            }
    }

    val launchGallery: () -> Unit = {
        viewModel.onScanLaunched(ScanViewModel.METHOD_GALLERY)
        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    // 3. Trigger Logic
    // rememberSaveable, not remember: if the activity is recreated (rotation, dark-mode switch,
    // etc.) this screen re-enters composition, and the auto-launch below must not run again --
    // it would reset an in-progress scan (processing / item selection) and reopen the scanner.
    var hasAutoLaunched by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(autoOpenGallery) {
        if (autoOpenGallery) {
            // Counts as this visit's auto-launch, so a later recreation doesn't open the scanner.
            hasAutoLaunched = true
            viewModel.reset()
            launchGallery()
            onGalleryOpened()
        }
    }

    // Auto-launch the document scanner immediately when entering the Scan tab
    LaunchedEffect(Unit) {
        if (!autoOpenGallery && !hasAutoLaunched) {
            viewModel.reset()
            run {
                hasAutoLaunched = true
                // First scan only: explain multi-page capture before Google's scanner opens.
                if (viewModel.preferenceManager.longReceiptTipShown) {
                    launchScanner()
                } else {
                    showLongReceiptTip = true
                }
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
                            pendingSelection = Triple(selectedItems, merchantName, purchaseDate)
                            showScanOptInDialog = true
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
                source = "scan",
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

        if (showLongReceiptTip) {
            AlertDialog(
                onDismissRequest = {
                    showLongReceiptTip = false
                    onBack()
                },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                icon = {
                    Icon(
                        Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                },
                title = {
                    Text(
                        text = "Long receipt?",
                        style = AppTextStyles.ScreenHeader,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                },
                text = {
                    Text(
                        text = "Take overlapping photos from top to bottom. Tap + to add each section, " +
                            "up to 5 photos. SnapReturn combines them into one receipt.",
                        style = AppTextStyles.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.preferenceManager.longReceiptTipShown = true
                            showLongReceiptTip = false
                            launchScanner()
                        },
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Got it", style = AppTextStyles.TitleLabel) }
                }
            )
        }

        if (showScanOptInDialog && pendingSelection != null) {
            val itemsCount = pendingSelection?.first?.size ?: 0
            val firstItemName = pendingSelection?.first?.firstOrNull()?.itemName ?: "Selected Item"
            val itemText = if (itemsCount == 1) "'$firstItemName'" else "$itemsCount items"

            val cancelAction = {
                showScanOptInDialog = false
                viewModel.reset()
                pendingSelection = null
                onBack()
            }

            AlertDialog(
                onDismissRequest = {
                    cancelAction()
                },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                icon = { Text("🎬", fontSize = 32.sp) },
                title = {
                    Text(
                        text = "Watch Video Ad to Save Items",
                        style = AppTextStyles.ScreenHeader,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                },
                text = {
                    Text(
                        text = "Free Tier users can watch a short video ad to save and track $itemText.",
                        style = AppTextStyles.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showScanOptInDialog = false
                            val activity = context as? Activity
                            val saveAction = {
                                pendingSelection?.let { (items, merchant, date) ->
                                    viewModel.confirmItemSelection(items, merchant, date)
                                }
                                pendingSelection = null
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
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = if (isSystemInDarkTheme()) Color.Black else Color.White
                        )
                    ) {
                        Icon(androidx.compose.material.icons.Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Watch Short Video Ad", style = AppTextStyles.TitleLabel)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            cancelAction()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel / Do Not Save", color = MaterialTheme.colorScheme.onSurfaceVariant, style = AppTextStyles.TitleLabel)
                    }
                }
            )
        }
    }
}

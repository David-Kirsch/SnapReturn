package com.snapreturn.app.presentation.ui.screens

import android.app.Activity
import android.util.Log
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
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_JPEG
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_FULL
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.snapreturn.app.domain.model.Receipt
import com.snapreturn.app.presentation.ui.screens.scan.*
import com.snapreturn.app.presentation.ui.viewmodel.ScanState
import com.snapreturn.app.presentation.ui.viewmodel.ScanViewModel

@Composable
fun ScanScreen(
    onReceiptScanned: (Receipt) -> Unit = { Log.d("ScanScreen", "Default onReceiptScanned called") },
    onBack: () -> Unit = { Log.d("ScanScreen", "Default onBack called") },
    autoOpenGallery: Boolean = false,
    onGalleryOpened: () -> Unit = {}
) {
    val context = LocalContext.current
    val viewModel: ScanViewModel = hiltViewModel()
    val scanState by viewModel.scanState.collectAsState()

    // 1. Configure the Document Scanner
    // SCANNER_MODE_FULL provides edge detection, green highlight, and auto-capture
    val options = remember {
        GmsDocumentScannerOptions.Builder()
            .setScannerMode(SCANNER_MODE_FULL)
            .setResultFormats(RESULT_FORMAT_JPEG)
            .setGalleryImportAllowed(true)
            .build()
    }
    
    val scanner = remember { GmsDocumentScanning.getClient(options) }

    // 2. Setup the Result Launchers
    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanningResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            scanningResult?.pages?.firstOrNull()?.let { page ->
                val uri = page.imageUri
                try {
                    val bitmap = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                        android.graphics.BitmapFactory.decodeStream(inputStream)
                    }
                    if (bitmap != null) {
                        viewModel.processImage(bitmap)
                    }
                } catch (e: Exception) {
                    Log.e("ScanScreen", "Failed to load scanned image", e)
                    onBack()
                }
            } ?: onBack()
        } else {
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
                    viewModel.processImage(bitmap)
                }
            } catch (e: Exception) {
                Log.e("ScanScreen", "Failed to load gallery image", e)
                onBack()
            }
        } else {
            onBack()
        }
    }

    // 3. Trigger Logic
    LaunchedEffect(autoOpenGallery) {
        if (autoOpenGallery) {
            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            onGalleryOpened()
        } else if (scanState is ScanState.Idle) {
            scanner.getStartScanIntent(context as Activity)
                .addOnSuccessListener { intentSender ->
                    scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                }
                .addOnFailureListener { e ->
                    Log.e("ScanScreen", "Failed to start scanner", e)
                    viewModel.setError("Scanner unavailable. Please try again.")
                }
        }
    }

    // 4. Success Hand-off
    LaunchedEffect(scanState) {
        if (scanState is ScanState.ScanSuccess) {
            onReceiptScanned((scanState as ScanState.ScanSuccess).receipt)
            viewModel.reset()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F0F))
    ) {
        when (scanState) {
            is ScanState.SelectItems -> {
                ItemSelectionScreen(
                    receipt = (scanState as ScanState.SelectItems).receipt,
                    onConfirm = { selectedIndices, merchantName ->
                        viewModel.confirmItemSelection(selectedIndices, merchantName)
                    },
                    onCancel = {
                        viewModel.reset()
                        onBack()
                    }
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
                        scanner.getStartScanIntent(context as Activity).addOnSuccessListener { 
                            scannerLauncher.launch(IntentSenderRequest.Builder(it).build())
                        }
                    },
                    onBack = onBack
                )
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
            }
        }
    }
}

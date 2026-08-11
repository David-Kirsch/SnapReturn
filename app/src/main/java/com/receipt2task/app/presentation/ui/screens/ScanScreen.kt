package com.receipt2task.app.presentation.ui.screens

import android.Manifest
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberPermissionState
import com.receipt2task.app.domain.model.Receipt
import com.receipt2task.app.presentation.ui.screens.scan.*
import com.receipt2task.app.presentation.ui.viewmodel.ScanState
import com.receipt2task.app.presentation.ui.viewmodel.ScanViewModel

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    onReceiptScanned: (Receipt) -> Unit = {},
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Create ViewModel with Hilt
    val viewModel: ScanViewModel = hiltViewModel()
    val scanState by viewModel.scanState.collectAsState()

    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)

    // Photo picker launcher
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
                Log.e("ScanScreen", "Failed to load image from gallery", e)
            }
        }
    }

    LaunchedEffect(Unit) {
        cameraPermissionState.launchPermissionRequest()
    }

    // Listen for successful scan
    LaunchedEffect(scanState) {
        if (scanState is ScanState.ScanSuccess) {
            val receipt = (scanState as ScanState.ScanSuccess).receipt
            onReceiptScanned(receipt)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F0F))
    ) {
        val permissionStatus = cameraPermissionState.status
        when {
            permissionStatus is com.google.accompanist.permissions.PermissionStatus.Granted -> {
                when (scanState) {
                    is ScanState.SelectItems -> {
                        ItemSelectionScreen(
                            receipt = (scanState as ScanState.SelectItems).receipt,
                            onConfirm = { selectedIndices, merchantName ->
                                viewModel.confirmItemSelection(selectedIndices, merchantName)
                            },
                            onCancel = {
                                viewModel.cancelItemSelection()
                            }
                        )
                    }
                    is ScanState.SavingItems -> {
                        ScanProcessingView(scanState = scanState)
                    }
                    is ScanState.ScanSuccess -> {
                        ScanResultView(
                            receipt = (scanState as ScanState.ScanSuccess).receipt,
                            onConfirm = {
                                viewModel.reset()
                                onReceiptScanned((scanState as ScanState.ScanSuccess).receipt)
                            },
                            onRetry = {
                                viewModel.reset()
                            }
                        )
                    }
                    is ScanState.ScanError -> {
                        ScanErrorView(
                            error = (scanState as ScanState.ScanError).message,
                            onRetry = { viewModel.reset() },
                            onBack = onBack
                        )
                    }
                    is ScanState.ProcessingImage, is ScanState.ExtractingText, is ScanState.ParsingReceipt -> {
                        ScanProcessingView(scanState = scanState)
                    }
                    else -> {
                        CameraView(
                            lifecycleOwner = lifecycleOwner,
                            context = context,
                            onImageCaptured = { bitmap ->
                                viewModel.processImage(bitmap)
                            },
                            onGallerySelected = {
                                photoPickerLauncher.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            onBack = onBack
                        )
                    }
                }
            }
            else -> {
                PermissionDeniedView(
                    onRequestPermission = { cameraPermissionState.launchPermissionRequest() },
                    onBack = onBack
                )
            }
        }
    }
}

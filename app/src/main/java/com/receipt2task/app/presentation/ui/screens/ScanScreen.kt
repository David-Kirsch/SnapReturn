package com.receipt2task.app.presentation.ui.screens

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberPermissionState
import com.receipt2task.app.di.ServiceLocator
import com.receipt2task.app.domain.model.Receipt
import com.receipt2task.app.presentation.ui.viewmodel.ScanState
import com.receipt2task.app.presentation.ui.viewmodel.ScanViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executor

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    onReceiptScanned: (Receipt) -> Unit = {},
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Create ViewModel with ServiceLocator
    val viewModel = remember {
        ScanViewModel(
            ServiceLocator.getScanReceiptUseCase(),
            ServiceLocator.getSaveReceiptWithSelectedItemsUseCase()
        )
    }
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

    // Listen for successful scan - DON'T create calendar events here
    // Calendar events will be created when items are added to the database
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
                        ScanProcessingScreen(scanState = scanState)
                    }
                    is ScanState.ScanSuccess -> {
                        ScanResultScreen(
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
                        ScanErrorScreen(
                            error = (scanState as ScanState.ScanError).message,
                            onRetry = { viewModel.reset() },
                            onBack = onBack
                        )
                    }
                    is ScanState.ProcessingImage, is ScanState.ExtractingText, is ScanState.ParsingReceipt -> {
                        ScanProcessingScreen(scanState = scanState)
                    }
                    else -> {
                        CameraScreen(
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
                PermissionDeniedScreen(
                    onRequestPermission = { cameraPermissionState.launchPermissionRequest() },
                    onBack = onBack
                )
            }
        }
    }
}

@Composable
@Suppress("DEPRECATION", "EXPERIMENTAL_IS_NOT_ENABLED")
private fun CameraScreen(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    context: Context,
    onImageCaptured: (Bitmap) -> Unit,
    onGallerySelected: () -> Unit,
    onBack: () -> Unit
) {
    val imageCapture = remember {
        ImageCapture.Builder()
            .setTargetRotation(android.view.Surface.ROTATION_0)
            .build()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Camera Preview
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(this.surfaceProvider)
                        }

                        try {
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageCapture
                            )
                        } catch (e: Exception) {
                            Log.e("CameraScreen", "Camera binding failed", e)
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top Bar with Back Button (commented out due to experimental API)
        // TopAppBar(
        //     title = { Text("Scan Receipt", color = Color.White) },
        //     navigationIcon = {
        //         IconButton(onClick = onBack) {
        //             Icon(
        //                 imageVector = Icons.Default.ArrowBack,
        //                 contentDescription = "Back",
        //                 tint = Color.White
        //             )
        //         }
        //     },
        //     colors = TopAppBarDefaults.topAppBarColors(
        //         containerColor = Color(0xFF121858).copy(alpha = 0.8f)
        //     ),
        //     modifier = Modifier.align(Alignment.TopCenter)
        // )

        // Capture and Gallery Buttons
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Gallery Button
            FloatingActionButton(
                onClick = onGallerySelected,
                modifier = Modifier.size(64.dp),
                containerColor = Color(0xFF333333),
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Default.Image,
                    contentDescription = "Pick from gallery",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }

            // Capture Button
            FloatingActionButton(
                onClick = {
                    captureImage(imageCapture, context, onImageCaptured)
                },
                modifier = Modifier.size(64.dp),
                containerColor = Color(0xFFFF4E00),
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Capture",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        // Guide Text
        Text(
            text = "Align receipt with frame and tap to scan",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, bottom = 190.dp),
            color = Color.White,
            fontSize = 12.sp
        )
    }
}

private fun captureImage(
    imageCapture: ImageCapture,
    context: Context,
    onImageCaptured: (Bitmap) -> Unit
) {
    val fileName = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
    val file = File(context.cacheDir, "${fileName}.jpg")

    val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()

    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                // Load bitmap from file
                val bitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                onImageCaptured(bitmap)
                file.delete()
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e("CameraScreen", "Image capture failed", exception)
            }
        }
    )
}

@Composable
private fun ScanProcessingScreen(scanState: ScanState) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.8f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = Color(0xFFFF4E00),
                strokeWidth = 4.dp
            )

            Text(
                text = when (scanState) {
                    is ScanState.ProcessingImage -> "Processing image..."
                    is ScanState.ExtractingText -> "Extracting items..."
                    is ScanState.ParsingReceipt -> "Parsing receipt..."
                    is ScanState.SavingItems -> "Saving selected items..."
                    else -> "Processing..."
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ScanResultScreen(
    receipt: Receipt,
    onConfirm: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F0F))
            .verticalScroll(rememberScrollState())
    ) {
        // Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF121858))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Success",
                tint = Color(0xFFFF4E00),
                modifier = Modifier.size(32.dp)
            )
        }

        Text(
            text = "Receipt Scanned",
            modifier = Modifier.padding(start = 16.dp, top = 24.dp),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        // Merchant Info
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Merchant",
                    fontSize = 12.sp,
                    color = Color(0xFF999999),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = receipt.merchantName,
                    fontSize = 16.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // Items
        Text(
            text = "Items (${receipt.items.size})",
            modifier = Modifier.padding(start = 16.dp, top = 8.dp),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )

        receipt.items.forEach { item ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.itemName,
                            fontSize = 13.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            text = "Returns by: ${item.returnDeadlineDate}",
                            fontSize = 11.sp,
                            color = Color(0xFF999999),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Action Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF333333)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Retry", color = Color.White)
            }

            Button(
                onClick = onConfirm,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4E00)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Confirm", color = Color.White)
            }
        }
    }
}

@Composable
private fun ScanErrorScreen(
    error: String,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F0F)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Error",
                tint = Color(0xFFCC0000),
                modifier = Modifier.size(48.dp)
            )

            Text(
                text = "Scan Failed",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Text(
                text = error,
                fontSize = 14.sp,
                color = Color(0xFF999999),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4E00)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Retry", color = Color.White)
            }

            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF333333)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Back", color = Color.White)
            }
        }
    }
}

@Composable
private fun PermissionDeniedScreen(
    onRequestPermission: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F0F)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Permission",
                tint = Color(0xFFCC0000),
                modifier = Modifier.size(48.dp)
            )

            Text(
                text = "Camera Permission Required",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Text(
                text = "This app needs camera access to scan receipts.",
                fontSize = 14.sp,
                color = Color(0xFF999999),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onRequestPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4E00)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Grant Permission", color = Color.White)
            }

            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF333333)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Back", color = Color.White)
            }
        }
    }
}

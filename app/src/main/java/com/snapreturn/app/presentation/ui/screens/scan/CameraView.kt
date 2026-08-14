package com.snapreturn.app.presentation.ui.screens.scan

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CameraView(
    lifecycleOwner: LifecycleOwner,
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
        // 1. Camera Preview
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
                            Log.e("CameraView", "Camera binding failed", e)
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Receipt Viewfinder Overlay
        // Dim the background and show a clear rectangle in the middle
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            
            // Viewfinder area: 85% width, centered vertically
            val viewfinderWidth = width * 0.85f
            val viewfinderHeight = height * 0.60f
            val left = (width - viewfinderWidth) / 2
            val top = (height - viewfinderHeight) / 2.5f // Shifted up slightly for ergonomic balance
            
            val viewfinderRect = Rect(
                offset = Offset(left, top),
                size = Size(viewfinderWidth, viewfinderHeight)
            )

            with(drawContext.canvas.nativeCanvas) {
                val checkPoint = saveLayer(null, null)

                // Fill entire screen with semi-transparent dimming
                drawRect(Color.Black.copy(alpha = 0.5f))

                // Cut out the viewfinder area (Destination Out)
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = viewfinderRect.topLeft,
                    size = viewfinderRect.size,
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    blendMode = BlendMode.Clear
                )

                restoreToCount(checkPoint)
            }

            // Draw white brackets at the corners of the cutout
            val bracketLength = 30.dp.toPx()
            val strokeWidth = 3.dp.toPx()
            val color = Color.White

            // Top Left
            drawLine(color, Offset(left, top + bracketLength), Offset(left, top), strokeWidth)
            drawLine(color, Offset(left, top), Offset(left + bracketLength, top), strokeWidth)

            // Top Right
            drawLine(color, Offset(left + viewfinderWidth, top + bracketLength), Offset(left + viewfinderWidth, top), strokeWidth)
            drawLine(color, Offset(left + viewfinderWidth, top), Offset(left + viewfinderWidth - bracketLength, top), strokeWidth)

            // Bottom Left
            drawLine(color, Offset(left, top + viewfinderHeight - bracketLength), Offset(left, top + viewfinderHeight), strokeWidth)
            drawLine(color, Offset(left, top + viewfinderHeight), Offset(left + bracketLength, top + viewfinderHeight), strokeWidth)

            // Bottom Right
            drawLine(color, Offset(left + viewfinderWidth, top + viewfinderHeight - bracketLength), Offset(left + viewfinderWidth, top + viewfinderHeight), strokeWidth)
            drawLine(color, Offset(left + viewfinderWidth, top + viewfinderHeight), Offset(left + viewfinderWidth - bracketLength, top + viewfinderHeight), strokeWidth)
        }

        // 3. UI Controls
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Guide Text
            Text(
                text = "Place receipt inside the frame",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.padding(bottom = 32.dp)
            )

            // Capture and Gallery Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 40.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery Button
                IconButton(
                    onClick = onGallerySelected,
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color.White.copy(alpha = 0.2f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = "Pick from gallery",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Shutter Button
                Button(
                    onClick = {
                        captureImage(imageCapture, context, onImageCaptured)
                    },
                    modifier = Modifier.size(80.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .background(Color.Transparent, CircleShape)
                            .border(2.dp, Color.Black.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        // Inner circle for a premium shutter look
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .background(Color.White, CircleShape)
                                .border(1.dp, Color.Black.copy(alpha = 0.1f), CircleShape)
                        )
                    }
                }

                // Back Button (hidden for balance, or could be Settings/Flash)
                Box(modifier = Modifier.size(56.dp))
            }
        }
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
                val fullBitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                
                // Crop to the viewfinder area (Central 85% width, 60% height)
                val croppedBitmap = cropToViewfinder(fullBitmap)
                
                onImageCaptured(croppedBitmap)
                file.delete()
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e("CameraView", "Image capture failed", exception)
            }
        }
    )
}

/**
 * Performs post-capture cropping to match the UI viewfinder area.
 * Targets the central 85% width and 60% height of the image.
 */
private fun cropToViewfinder(fullBitmap: Bitmap): Bitmap {
    val width = fullBitmap.width
    val height = fullBitmap.height
    
    val cropWidth = (width * 0.85f).toInt()
    val cropHeight = (height * 0.60f).toInt()
    
    val startX = (width - cropWidth) / 2
    val startY = (height - cropHeight) / 3 // Slightly higher than center to match UI
    
    return try {
        Bitmap.createBitmap(fullBitmap, startX, startY, cropWidth, cropHeight)
    } catch (e: Exception) {
        Log.e("CameraView", "Cropping failed, returning full image", e)
        fullBitmap
    }
}

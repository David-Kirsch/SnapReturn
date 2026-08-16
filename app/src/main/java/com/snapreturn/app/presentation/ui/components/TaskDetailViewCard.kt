package com.snapreturn.app.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.snapreturn.app.domain.model.ReceiptItem
import com.snapreturn.app.presentation.utils.BarcodeManager
import java.time.format.DateTimeFormatter

@Composable
fun TaskDetailViewCard(
    task: ReceiptItem,
    onClose: () -> Unit,
    onMarkAsReturned: (ReceiptItem) -> Unit = {},
    onRevertReturn: (ReceiptItem) -> Unit = {},
    onViewWarranty: (ReceiptItem) -> Unit = {},
    barcodeManager: BarcodeManager
) {
    val cardShape = RoundedCornerShape(32.dp)
    var showFullImage by remember { mutableStateOf(false) }
    var showFullBarcode by remember { mutableStateOf(false) }
    var showDeadlineNotice by remember { mutableStateOf(false) }
    var showAIScanNotice by remember { mutableStateOf(false) }

    val barcodeBitmap = remember(task.barcodeValue, task.barcodeFormat) {
        task.barcodeValue?.let { value ->
            barcodeManager.generateCleanBarcode(value, task.barcodeFormat)
        }
    }

    // Brushed Steel Plate Gradient for Main Feature Card
    val BrushedSteelCardGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFFFFF), // Top specular reflection
            Color(0xFFE8ECEF), // Upper light metal face
            Color(0xFFD0D5DD), // Mid-tone silver steel
            Color(0xFFB8BDC6)  // Bottom edge bevel shading
        )
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .shadow(
                elevation = 12.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = 0.4f),
                spotColor = Color.Black.copy(alpha = 0.5f)
            )
            .clip(cardShape)
            .border(
                width = 1.5.dp,
                color = Color(0xFF8A909A),
                shape = cardShape
            )
            .background(brush = BrushedSteelCardGradient)
            .padding(1.dp)
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.9f),
                shape = RoundedCornerShape(31.dp)
            )
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: Title & Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (task.imageUri != null) {
                        IconButton(
                            onClick = { showAIScanNotice = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "AI Info",
                                tint = Color(0xFF1E2022),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = "Item Details",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F1115)
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color(0xFF4A505A)
                    )
                }
            }

            // Task Name Display
            ViewField(
                label = "Item Title",
                value = task.itemName,
                isMultiLine = true
            )

            // Price & Deadline Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ViewField(
                    label = "Price",
                    value = "$${String.format("%.2f", task.totalPrice)}",
                    modifier = Modifier.weight(1f)
                )

                val deadlineColor = when {
                    task.isDeadlineManuallyEdited -> Color(0xFF0F1115) // Black
                    task.confidence == "high" -> Color(0xFF2E7D32) // Green
                    task.confidence == "low" -> Color(0xFFF57C00) // Amber/Orange
                    else -> Color(0xFF0F1115)
                }

                val confidenceText = if (!task.isDeadlineManuallyEdited && task.confidence != null) {
                    "Confidence level: ${task.confidence.replaceFirstChar { it.uppercase() }}"
                } else null

                ViewField(
                    label = "Deadline",
                    value = task.returnDeadlineDate.format(
                        DateTimeFormatter.ofPattern("MMM dd, yyyy")
                    ),
                    icon = Icons.Default.CalendarToday,
                    iconColor = Color.Black,
                    valueColor = deadlineColor,
                    trailingIcon = if (!task.isDeadlineManuallyEdited && task.confidence != null) Icons.Default.Info else null,
                    onTrailingIconClick = { showDeadlineNotice = true },
                    subtitle = confidenceText,
                    modifier = Modifier.weight(1f)
                )
            }

            // Notes / Return Instructions Display
            ViewField(
                label = "Notes / Return Policy",
                value = task.notes ?: "No additional notes.",
                isMultiLine = true
            )

            // Returned Status Section
            if (task.isReturned) {
                ViewField(
                    label = "Returned On",
                    value = task.returnedAt?.let {
                        java.time.Instant.ofEpochMilli(it)
                            .atZone(java.time.ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm"))
                    } ?: "Unknown Date",
                    icon = Icons.Default.Check
                )
            }

            // Receipt Image Section
            task.imageUri?.let { uri ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Receipt Image",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF4A505A)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.4f))
                        .border(1.dp, Color(0xFF8A909A), RoundedCornerShape(12.dp))
                        .clickable { showFullImage = true }
                ) {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Receipt Image",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }

            // Barcode Section
            barcodeBitmap?.let { bitmap ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Store Barcode",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF4A505A)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, Color(0xFF8A909A), RoundedCornerShape(12.dp))
                        .clickable { showFullBarcode = true }
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Barcode",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp),
                        contentScale = ContentScale.FillBounds,
                        filterQuality = FilterQuality.None
                    )
                    task.barcodeValue?.let {
                        Text(
                            text = it,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color.Black,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))

            // Warranty Details Button (Added for Warranty Passport)
            val buttonShape = RoundedCornerShape(16.dp)
            if (task.hasWarranty) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .shadow(elevation = 4.dp, shape = buttonShape)
                        .clip(buttonShape)
                        .border(1.5.dp, Color(0xFF154E56), buttonShape)
                        .background(brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFE8F8F0),
                                Color(0xFFD1F2E1),
                                Color(0xFF80E8B8).copy(alpha = 0.5f),
                                Color(0xFF80E8B8).copy(alpha = 0.3f)
                            )
                        ))
                        .padding(1.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(15.dp))
                        .clickable {
                            onViewWarranty(task)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🛡️", fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Warranty Passport",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF154E56)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Returned Button
            val SteelPlateGradient = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFF2F4F7),
                    Color(0xFFDCDFE5),
                    Color(0xFFBCC1CA),
                    Color(0xFFA0A5B0)
                )
            )

            if (!task.isReturned) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .shadow(elevation = 4.dp, shape = buttonShape)
                        .clip(buttonShape)
                        .border(1.5.dp, Color(0xFF5E646E), buttonShape)
                        .background(brush = SteelPlateGradient)
                        .padding(1.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(15.dp))
                        .clickable {
                            onMarkAsReturned(task)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Mark as Returned",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0C0D10)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Returned",
                            modifier = Modifier.size(20.dp),
                            tint = Color(0xFF0C0D10)
                        )
                    }
                }
            } else {
                // Undo Return Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .shadow(elevation = 4.dp, shape = buttonShape)
                        .clip(buttonShape)
                        .border(1.5.dp, Color(0xFF5E646E), buttonShape)
                        .background(brush = SteelPlateGradient)
                        .padding(1.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(15.dp))
                        .clickable {
                            onRevertReturn(task)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Undo Return Status",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0C0D10)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Default.Close, // Using Close for "Undo"
                            contentDescription = "Undo",
                            modifier = Modifier.size(20.dp),
                            tint = Color(0xFF0C0D10)
                        )
                    }
                }
            }
        }
    }

    // Full Image Viewer Dialog
    if (showFullImage && task.imageUri != null) {
        Dialog(
            onDismissRequest = { showFullImage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                ZoomableImage(
                    model = task.imageUri,
                    contentDescription = "Full Receipt Image",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                
                IconButton(
                    onClick = { showFullImage = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }

    // Full Barcode Viewer Dialog
    if (showFullBarcode && barcodeBitmap != null && task.barcodeValue != null) {
        BarcodeViewerDialog(
            barcodeBitmap = barcodeBitmap,
            barcodeValue = task.barcodeValue,
            onDismiss = { showFullBarcode = false }
        )
    }

    // Deadline Notice Dialog
    if (showDeadlineNotice) {
        AlertDialog(
            onDismissRequest = { showDeadlineNotice = false },
            containerColor = Color.White,
            tonalElevation = 0.dp,
            confirmButton = {
                TextButton(onClick = { showDeadlineNotice = false }) {
                    Text("Got it")
                }
            },
            title = { Text("Return Deadline Notice") },
            text = {
                Text(
                    "This return date is an AI-generated estimate calculated from the scanned merchant and item category. Policies can vary based on payment method or store discretion. Always cross-check with your physical or original store receipt."
                )
            }
        )
    }

    // AI Scan Notice Dialog
    if (showAIScanNotice) {
        AlertDialog(
            onDismissRequest = { showAIScanNotice = false },
            containerColor = Color.White,
            tonalElevation = 0.dp,
            confirmButton = {
                TextButton(onClick = { showAIScanNotice = false }) {
                    Text("Got it")
                }
            },
            title = { Text("AI Scan Notice") },
            text = {
                Text(
                    "Details on this card were automatically extracted from your scanned receipt. OCR / AI and policy calculations can occasionally misread text—please double-check critical details against your original physical receipt."
                )
            }
        )
    }
}

@Composable
private fun ViewField(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    iconColor: Color = Color(0xFF287983),
    isMultiLine: Boolean = false,
    valueColor: Color = Color(0xFF0F1115),
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onTrailingIconClick: () -> Unit = {},
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF4A505A)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = if (subtitle != null) 0.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = iconColor
                )
            }
            Text(
                text = value,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = if (isMultiLine) 10 else 1,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (trailingIcon != null) {
                IconButton(
                    onClick = onTrailingIconClick,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = "More Info",
                        modifier = Modifier.size(16.dp),
                        tint = Color.Gray
                    )
                }
            }
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = Color.Gray.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = 1.dp) // Tighten the gap to ~5px equivalent
                    .padding(start = if (icon != null) 26.dp else 0.dp)
            )
        }
    }
}

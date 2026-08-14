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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.snapreturn.app.ui.theme.DarkTeal
import com.snapreturn.app.ui.theme.TextDarkGrey
import com.snapreturn.app.ui.theme.TextMutedGrey
import coil.compose.AsyncImage
import com.snapreturn.app.domain.model.ReceiptItem
import com.snapreturn.app.presentation.utils.BarcodeManager
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailEditCard(
    task: ReceiptItem,
    onSaveTask: (ReceiptItem) -> Unit,
    onClose: () -> Unit,
    barcodeManager: BarcodeManager
) {
    var title by remember(task) { mutableStateOf(task.itemName) }
    var priceText by remember(task) { mutableStateOf(String.format("%.2f", task.totalPrice)) }
    var notesText by remember(task) { mutableStateOf(task.notes ?: "") }
    var selectedDate by remember(task) { mutableStateOf(task.returnDeadlineDate) }
    var isDeadlineEdited by remember(task) { mutableStateOf(task.isDeadlineManuallyEdited) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showFullImage by remember { mutableStateOf(false) }
    var showFullBarcode by remember { mutableStateOf(false) }

    val barcodeBitmap = remember(task.barcodeValue, task.barcodeFormat) {
        task.barcodeValue?.let { value ->
            barcodeManager.generateCleanBarcode(value, task.barcodeFormat)
        }
    }

    val cardShape = RoundedCornerShape(32.dp)

    // Brushed Steel Plate Gradient for Main Feature Card
    val BrushedSteelCardGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFFFFF), // Top specular reflection
            Color(0xFFE8ECEF), // Upper light metal face
            Color(0xFFD0D5DD), // Mid-tone silver steel
            Color(0xFFB8BDC6)  // Bottom edge bevel shading
        )
    )

    // High-Contrast Button Gradient
    val SteelPlateGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFF2F4F7),
            Color(0xFFDCDFE5),
            Color(0xFFBCC1CA),
            Color(0xFFA0A5B0)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit",
                        tint = Color(0xFF1E2022),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Edit Item Details",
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

            // Task Name Field
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Task Title") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.6f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.4f),
                    focusedBorderColor = Color(0xFF121858),
                    unfocusedBorderColor = Color(0xFF8A909A)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Price & Deadline Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Price ($)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White.copy(alpha = 0.6f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.4f),
                        focusedBorderColor = Color(0xFF121858),
                        unfocusedBorderColor = Color(0xFF8A909A)
                    ),
                    modifier = Modifier.weight(1f)
                )

                // Clickable Deadline Pill
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .background(
                            color = Color.White.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(4.dp)
                        )
                        .border(1.dp, Color(0xFF8A909A), RoundedCornerShape(4.dp))
                        .padding(horizontal = 12.dp)
                        .clickable { showDatePicker = true },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "Deadline",
                            modifier = Modifier.size(16.dp),
                            tint = Color(0xFF4A505A)
                        )
                        Text(
                            text = selectedDate.format(
                                DateTimeFormatter.ofPattern("MMM dd, yyyy")
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0F1115)
                        )
                    }
                }
            }

            // Notes / Return Instructions Field
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Notes / Return Policy") },
                maxLines = 2,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.6f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.4f),
                    focusedBorderColor = Color(0xFF121858),
                    unfocusedBorderColor = Color(0xFF8A909A)
                ),
                modifier = Modifier.fillMaxWidth()
            )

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
                        .height(120.dp)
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

            Spacer(modifier = Modifier.height(4.dp))

            // Metallic Save Button
            val buttonShape = RoundedCornerShape(16.dp)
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
                        val parsedPrice = priceText.toDoubleOrNull() ?: task.totalPrice
                        val updatedTask = task.copy(
                            itemName = title,
                            totalPrice = parsedPrice,
                            notes = notesText.ifBlank { null },
                            returnDeadlineDate = selectedDate,
                            isDeadlineManuallyEdited = isDeadlineEdited
                        )
                        onSaveTask(updatedTask)
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Save Changes",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0C0D10)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Save",
                        modifier = Modifier.size(20.dp),
                        tint = Color(0xFF0C0D10)
                    )
                }
            }
        }
    }

    // Date Picker Dialog
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(java.time.ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        val datePickerColors = DatePickerDefaults.colors(
            containerColor = Color.White,
            titleContentColor = DarkTeal,
            headlineContentColor = DarkTeal,
            todayContentColor = DarkTeal,
            todayDateBorderColor = DarkTeal,
            selectedDayContainerColor = DarkTeal,
            selectedDayContentColor = Color.White,
            dayContentColor = TextDarkGrey,
            weekdayContentColor = TextMutedGrey,
            navigationContentColor = DarkTeal
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = datePickerColors,
            confirmButton = {
                Button(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val newDate = java.time.Instant.ofEpochMilli(millis)
                                .atZone(java.time.ZoneId.of("UTC"))
                                .toLocalDate()
                            if (newDate != selectedDate) {
                                selectedDate = newDate
                                isDeadlineEdited = true
                            }
                        }
                        showDatePicker = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DarkTeal)
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = TextMutedGrey)
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = datePickerColors,
                modifier = Modifier.padding(12.dp)
            )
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
}

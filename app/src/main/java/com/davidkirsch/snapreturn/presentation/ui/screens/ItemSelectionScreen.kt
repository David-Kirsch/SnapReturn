package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.ui.theme.DarkTeal
import com.davidkirsch.snapreturn.ui.theme.LightCanvas
import com.davidkirsch.snapreturn.ui.theme.TextDarkGrey
import com.davidkirsch.snapreturn.ui.theme.TextMutedGrey
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * ItemSelectionScreen - Allows user to select which receipt items to create tasks for
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSelectionScreen(
    receipt: Receipt,
    onConfirm: (selectedItems: List<com.davidkirsch.snapreturn.domain.model.ReceiptItem>, merchantName: String, purchaseDate: LocalDate) -> Unit,
    onCancel: () -> Unit,
    isSubscribed: Boolean = true,
    modifier: Modifier = Modifier
) {
    var selectedIndices by remember { mutableStateOf(setOf<Int>()) }
    var itemsState by remember { mutableStateOf(receipt.items) }
    var merchantName by remember { mutableStateOf(receipt.merchantName) }
    var purchaseDate by remember { mutableStateOf(receipt.purchaseDate) }
    var dateAdjusted by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val showDateWarning = !receipt.isPurchaseDateFound && !dateAdjusted

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LightCanvas)
    ) {
        // Header with receipt info
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "Review Receipt Items",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDarkGrey
                )
                Spacer(modifier = Modifier.height(12.dp))

                // Editable merchant name
                OutlinedTextField(
                    value = merchantName,
                    onValueChange = { merchantName = it },
                    label = { Text("Merchant Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = DarkTeal,
                        focusedLabelColor = DarkTeal
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Editable purchase date
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .then(
                            if (showDateWarning) {
                                Modifier.border(1.5.dp, Color.Red, RoundedCornerShape(12.dp))
                            } else {
                                Modifier
                            }
                        )
                        .background(LightCanvas, RoundedCornerShape(12.dp))
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "Edit Purchase Date",
                            modifier = Modifier.size(20.dp),
                            tint = DarkTeal
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Purchase Date",
                                fontSize = 10.sp,
                                color = TextMutedGrey
                            )
                            Text(
                                text = purchaseDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy")),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDarkGrey
                            )
                        }
                    }
                }

                if (showDateWarning) {
                    Text(
                        text = "Purchase date was not found, please adjust if needed.",
                        color = Color.Red,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Select items you want to create tasks for:",
                    fontSize = 13.sp,
                    color = TextMutedGrey,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                )
                
                if (!isSubscribed) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = Color.Red.copy(alpha = 0.05f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color.Red.copy(alpha = 0.1f))
                    ) {
                        Text(
                            text = "Free Tier: You can track 1 item at a time.",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Red.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }

        // Items list with checkboxes
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            itemsIndexed(itemsState) { index, item ->
                ItemSelectionRow(
                    item = item,
                    purchaseDate = purchaseDate,
                    isSelected = selectedIndices.contains(index),
                    onSelectionChanged = { isSelected ->
                        selectedIndices = if (isSelected) {
                            selectedIndices + index
                        } else {
                            selectedIndices - index
                        }
                    },
                    onItemUpdated = { updatedItem ->
                        itemsState = itemsState.toMutableList().apply {
                            set(index, updatedItem)
                        }
                    }
                )
            }
        }

        // Action buttons
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shadowElevation = 8.dp,
            color = Color.White
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .padding(bottom = 60.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = TextMutedGrey
                    )
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Cancel",
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 4.dp)
                    )
                    Text("Cancel")
                }

                Button(
                    onClick = {
                        val selectedItems = itemsState.filterIndexed { index, _ -> selectedIndices.contains(index) }
                        onConfirm(selectedItems, merchantName, purchaseDate)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    enabled = selectedIndices.isNotEmpty() && merchantName.isNotBlank() && (isSubscribed || selectedIndices.size == 1),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSubscribed || selectedIndices.size <= 1) DarkTeal else Color.Gray
                    )
                ) {
                    val btnText = if (!isSubscribed && selectedIndices.size > 1) "Limit Reached" else "Create Tasks (${selectedIndices.size})"
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Confirm",
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 4.dp),
                        tint = Color.White
                    )
                    Text(btnText)
                }
            }
        }
        Spacer(modifier = Modifier.height(45.dp))
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = purchaseDate.atStartOfDay(java.time.ZoneId.of("UTC")).toInstant().toEpochMilli()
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
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val newDate = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.of("UTC")).toLocalDate()
                        purchaseDate = newDate
                        dateAdjusted = true

                        // Automatically update all item deadlines/expiries based on the new purchase date
                        itemsState = itemsState.map { item ->
                            val newReturnDeadline = if (item.returnPolicyDays >= 0) {
                                newDate.plusDays(item.returnPolicyDays.toLong())
                            } else {
                                newDate.minusDays(1)
                            }

                            val updatedLayers = item.coverageLayers.map { layer ->
                                when (layer.type) {
                                    com.davidkirsch.snapreturn.domain.model.CoverageType.RETAILER_RETURN ->
                                        layer.copy(startDateString = newDate.toString(), expiryDateString = newReturnDeadline.toString())
                                    com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN,
                                    com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED ->
                                        layer.copy(startDateString = newDate.toString(), expiryDateString = newDate.plusMonths(layer.durationMonths.toLong()).toString())
                                    else -> layer
                                }
                            }

                            item.copy(
                                purchaseDateString = newDate.toString(),
                                returnDeadlineDateString = newReturnDeadline.toString(),
                                warrantyExpiryDateString = if (item.hasWarranty) {
                                    newDate.plusMonths(item.warrantyMonths.toLong()).toString()
                                } else {
                                    null
                                },
                                coverageLayers = updatedLayers
                            )
                        }
                    }
                    showDatePicker = false
                }) { Text("OK", fontWeight = FontWeight.Bold, color = DarkTeal) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = TextMutedGrey)
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = datePickerColors
            )
        }
    }
}

@Composable
private fun ItemSelectionRow(
    item: com.davidkirsch.snapreturn.domain.model.ReceiptItem,
    purchaseDate: LocalDate,
    isSelected: Boolean,
    onSelectionChanged: (Boolean) -> Unit,
    onItemUpdated: (com.davidkirsch.snapreturn.domain.model.ReceiptItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White, shape = RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = onSelectionChanged,
                modifier = Modifier.size(24.dp),
                colors = CheckboxDefaults.colors(
                    checkedColor = DarkTeal
                )
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.itemName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDarkGrey,
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        color = com.davidkirsch.snapreturn.ui.theme.TaskTileBackground,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = item.category,
                            fontSize = 10.sp,
                            color = DarkTeal,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                val deadlineText = if (item.returnPolicyDays >= 0) {
                    "Return by: ${item.returnDeadlineDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                } else {
                    "Policy will be fetched after selection"
                }

                Text(
                    text = deadlineText,
                    fontSize = 12.sp,
                    color = if (item.returnPolicyDays >= 0) TextMutedGrey else DarkTeal,
                    fontWeight = if (item.returnPolicyDays >= 0) FontWeight.Normal else FontWeight.Medium
                )
            }
        }

        // Warranty Card
        val durableCategories = listOf("Electronics", "Home", "Jewelry", "Accessories")
        if (item.hasWarranty || item.category in durableCategories) {
            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                color = LightCanvas,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🛡️", fontSize = 16.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Warranty Protection",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDarkGrey
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = item.hasWarranty,
                            onCheckedChange = { checked ->
                                val newMonths = if (checked && item.warrantyMonths == 0) 12 else item.warrantyMonths
                                val newType = if (checked && item.warrantyType == null) "MANUFACTURER" else item.warrantyType

                                // Sync coverage layers list if it exists
                                val updatedLayers = item.coverageLayers.map { layer ->
                                    if (layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN ||
                                        layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED) {
                                        layer.copy(durationMonths = newMonths)
                                    } else layer
                                }

                                onItemUpdated(item.copy(
                                    hasWarranty = checked,
                                    warrantyType = newType,
                                    warrantyMonths = newMonths,
                                    warrantyExpiryDateString = if (checked) purchaseDate.plusMonths(newMonths.toLong()).toString() else null,
                                    coverageLayers = updatedLayers
                                ))
                            },
                            modifier = Modifier.size(24.dp),
                            colors = CheckboxDefaults.colors(checkedColor = DarkTeal)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (item.warrantyMonths >= 12) {
                                val yrs = item.warrantyMonths / 12
                                "Track $yrs-Year ${item.warrantyType ?: "Manufacturer"} Warranty"
                            } else {
                                "Track ${item.warrantyMonths}-Month ${item.warrantyType ?: "Manufacturer"} Warranty"
                            },
                            fontSize = 13.sp,
                            color = TextDarkGrey
                        )
                    }

                    if (item.hasWarranty) {
                        Spacer(modifier = Modifier.height(8.dp))

                        val expiryDate = item.warrantyExpiryDate ?: purchaseDate.plusMonths(item.warrantyMonths.toLong())
                        Text(
                            "Expires: ${expiryDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}",
                            fontSize = 12.sp,
                            color = TextMutedGrey,
                            modifier = Modifier.padding(start = 32.dp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.padding(start = 32.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WarrantyChip("1 Yr", item.warrantyMonths == 12) {
                                val updatedLayers = item.coverageLayers.map { layer ->
                                    if (layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN ||
                                        layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED) {
                                        layer.copy(durationMonths = 12)
                                    } else layer
                                }
                                onItemUpdated(item.copy(
                                    warrantyMonths = 12,
                                    warrantyExpiryDateString = purchaseDate.plusMonths(12).toString(),
                                    coverageLayers = updatedLayers
                                ))
                            }
                            WarrantyChip("2 Yrs", item.warrantyMonths == 24) {
                                val updatedLayers = item.coverageLayers.map { layer ->
                                    if (layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN ||
                                        layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED) {
                                        layer.copy(durationMonths = 24)
                                    } else layer
                                }
                                onItemUpdated(item.copy(
                                    warrantyMonths = 24,
                                    warrantyExpiryDateString = purchaseDate.plusMonths(24).toString(),
                                    coverageLayers = updatedLayers
                                ))
                            }
                            WarrantyChip("Custom", item.warrantyMonths != 12 && item.warrantyMonths != 24) {
                                val updatedLayers = item.coverageLayers.map { layer ->
                                    if (layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN ||
                                        layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED) {
                                        layer.copy(durationMonths = 36)
                                    } else layer
                                }
                                onItemUpdated(item.copy(
                                    warrantyMonths = 36,
                                    warrantyExpiryDateString = purchaseDate.plusMonths(36).toString(),
                                    coverageLayers = updatedLayers
                                ))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WarrantyChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) DarkTeal else Color.White,
        shape = RoundedCornerShape(16.dp),
        border = if (selected) null else BorderStroke(1.dp, Color.Black.copy(alpha = 0.1f)),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else TextMutedGrey,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

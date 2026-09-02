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
    currentActiveCount: Int = 0,
    modifier: Modifier = Modifier
) {
    var selectedIndices by remember { mutableStateOf(setOf<Int>()) }
    var itemsState by remember { mutableStateOf(receipt.items) }
    var merchantName by remember { mutableStateOf(receipt.merchantName) }
    var purchaseDate by remember { mutableStateOf(receipt.purchaseDate) }
    var dateAdjusted by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val MAX_ACTIVE_ITEMS = 10
    val willExceedLimit = currentActiveCount + selectedIndices.size > MAX_ACTIVE_ITEMS
    val showDateWarning = !receipt.isPurchaseDateFound && !dateAdjusted

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header with receipt info
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "Review Receipt Items",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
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
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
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
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "Edit Purchase Date",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Purchase Date",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = purchaseDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy")),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                } else if (willExceedLimit) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = Color.Red.copy(alpha = 0.05f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color.Red.copy(alpha = 0.1f))
                    ) {
                        Text(
                            text = "Limit Reached: You can track a maximum of $MAX_ACTIVE_ITEMS items at once. Please remove an item or wait for one to expire.",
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
            color = MaterialTheme.colorScheme.surface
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
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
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
                    enabled = selectedIndices.isNotEmpty() && merchantName.isNotBlank() && (isSubscribed || selectedIndices.size == 1) && !willExceedLimit,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if ((isSubscribed || selectedIndices.size <= 1) && !willExceedLimit) MaterialTheme.colorScheme.primary else Color.Gray,
                        contentColor = if ((isSubscribed || selectedIndices.size <= 1) && !willExceedLimit) Color.Black else Color.White
                    )
                ) {
                    val btnText = if (!isSubscribed && selectedIndices.size > 1) {
                        "Limit Reached"
                    } else if (willExceedLimit) {
                        "Max Items Reached"
                    } else {
                        "Create Tasks (${selectedIndices.size})"
                    }
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Confirm",
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 4.dp)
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
            .background(MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp))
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
                    checkedColor = MaterialTheme.colorScheme.primary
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
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = item.category,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.primary,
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
                    color = if (item.returnPolicyDays >= 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    fontWeight = if (item.returnPolicyDays >= 0) FontWeight.Normal else FontWeight.Medium
                )
            }
        }

        // Warranty Card
        val durableCategories = listOf("Electronics", "Home", "Jewelry", "Accessories")
        if (item.hasWarranty || item.category in durableCategories) {
            var showCustomDialog by remember { mutableStateOf(false) }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                color = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("🛡️", fontSize = 16.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Warranty Protection",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (item.hasWarranty) {
                            // Toggle between Manufacturer and Store Plan
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val isMfr = item.warrantyType != "STORE_PLAN"
                                val activeColor = MaterialTheme.colorScheme.primary
                                val inactiveColor = Color.Transparent
                                val activeTextColor = Color.Black
                                val inactiveTextColor = MaterialTheme.colorScheme.onSurfaceVariant

                                Box(
                                    modifier = Modifier
                                        .background(if (isMfr) activeColor else inactiveColor, RoundedCornerShape(10.dp))
                                        .clickable {
                                            onItemUpdated(item.copy(warrantyType = "MANUFACTURER"))
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Mfr", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isMfr) activeTextColor else inactiveTextColor)
                                }
                                Box(
                                    modifier = Modifier
                                        .background(if (!isMfr) activeColor else inactiveColor, RoundedCornerShape(10.dp))
                                        .clickable {
                                            onItemUpdated(item.copy(warrantyType = "STORE_PLAN"))
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Store", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (!isMfr) activeTextColor else inactiveTextColor)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = item.hasWarranty,
                            onCheckedChange = { checked ->
                                val newMonths = if (checked && item.warrantyMonths <= 0) 12 else item.warrantyMonths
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
                            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        
                        val displayType = if (item.warrantyType == "STORE_PLAN") "Store Protection" else "Manufacturer Warranty"
                        val displayMonths = if (item.warrantyMonths <= 0) 12 else item.warrantyMonths
                        
                        Text(
                            text = if (displayMonths >= 12 && displayMonths % 12 == 0) {
                                val yrs = displayMonths / 12
                                "Track $yrs-Year $displayType"
                            } else {
                                "Track $displayMonths-Month $displayType"
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (item.hasWarranty) {
                        Spacer(modifier = Modifier.height(8.dp))

                        val displayMonths = if (item.warrantyMonths <= 0) 12 else item.warrantyMonths
                        val expiryDate = item.warrantyExpiryDate ?: purchaseDate.plusMonths(displayMonths.toLong())
                        Text(
                            "Expires: ${expiryDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 32.dp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.padding(start = 32.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WarrantyChip("1 Yr", item.warrantyMonths == 12) {
                                updateWarrantyDuration(12, item, purchaseDate, onItemUpdated)
                            }
                            WarrantyChip("2 Yrs", item.warrantyMonths == 24) {
                                updateWarrantyDuration(24, item, purchaseDate, onItemUpdated)
                            }
                            val isCustom = item.warrantyMonths != 12 && item.warrantyMonths != 24
                            WarrantyChip(
                                label = if (isCustom && item.warrantyMonths > 0) {
                                    if (item.warrantyMonths % 12 == 0) "${item.warrantyMonths / 12} Yrs" else "${item.warrantyMonths} Mo"
                                } else "Custom",
                                selected = isCustom
                            ) {
                                showCustomDialog = true
                            }
                        }
                    }

                    if (showCustomDialog) {
                        CustomWarrantyDialog(
                            initialMonths = item.warrantyMonths,
                            onDismiss = { showCustomDialog = false },
                            onConfirm = { months ->
                                updateWarrantyDuration(months, item, purchaseDate, onItemUpdated)
                                showCustomDialog = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WarrantyChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

private fun updateWarrantyDuration(
    months: Int,
    item: com.davidkirsch.snapreturn.domain.model.ReceiptItem,
    purchaseDate: LocalDate,
    onItemUpdated: (com.davidkirsch.snapreturn.domain.model.ReceiptItem) -> Unit
) {
    val updatedLayers = item.coverageLayers.map { layer ->
        if (layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN ||
            layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED) {
            layer.copy(durationMonths = months, expiryDateString = purchaseDate.plusMonths(months.toLong()).toString())
        } else layer
    }
    onItemUpdated(item.copy(
        warrantyMonths = months,
        warrantyExpiryDateString = purchaseDate.plusMonths(months.toLong()).toString(),
        coverageLayers = updatedLayers
    ))
}

@Composable
fun CustomWarrantyDialog(
    initialMonths: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var textValue by remember { mutableStateOf(if (initialMonths > 0) (initialMonths / 12).toString() else "3") }
    var unitIsYears by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Custom Duration", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column {
                Text("Enter the length of protection:", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = { if (it.all { char -> char.isDigit() }) textValue = it },
                        modifier = Modifier.width(100.dp),
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
                            .padding(4.dp)
                    ) {
                        Text(
                            "Years",
                            modifier = Modifier
                                .background(if (unitIsYears) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(6.dp))
                                .clickable { unitIsYears = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            color = if (unitIsYears) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Months",
                            modifier = Modifier
                                .background(if (!unitIsYears) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(6.dp))
                                .clickable { unitIsYears = false }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            color = if (!unitIsYears) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val num = textValue.toIntOrNull() ?: 0
                    val totalMonths = if (unitIsYears) num * 12 else num
                    if (totalMonths > 0) onConfirm(totalMonths)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.Black
                )
            ) {
                Text("Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

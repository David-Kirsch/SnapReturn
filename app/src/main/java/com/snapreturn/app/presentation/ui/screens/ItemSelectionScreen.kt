package com.snapreturn.app.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.snapreturn.app.domain.model.Receipt
import com.snapreturn.app.ui.theme.DarkTeal
import com.snapreturn.app.ui.theme.LightCanvas
import com.snapreturn.app.ui.theme.MintAccent
import com.snapreturn.app.ui.theme.TextDarkGrey
import com.snapreturn.app.ui.theme.TextMutedGrey
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * ItemSelectionScreen - Allows user to select which receipt items to create tasks for
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSelectionScreen(
    receipt: Receipt,
    onConfirm: (selectedIndices: Set<Int>, merchantName: String, purchaseDate: LocalDate) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedIndices by remember { mutableStateOf(setOf<Int>()) }
    var merchantName by remember { mutableStateOf(receipt.merchantName) }
    var purchaseDate by remember { mutableStateOf(receipt.purchaseDate) }
    var showDatePicker by remember { mutableStateOf(false) }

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

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Select items you want to create tasks for:",
                    fontSize = 13.sp,
                    color = TextMutedGrey,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                )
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
            itemsIndexed(receipt.items) { index, item ->
                ItemSelectionRow(
                    item = item,
                    isSelected = selectedIndices.contains(index),
                    onSelectionChanged = { isSelected ->
                        selectedIndices = if (isSelected) {
                            selectedIndices + index
                        } else {
                            selectedIndices - index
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
                    onClick = { onConfirm(selectedIndices, merchantName, purchaseDate) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    enabled = selectedIndices.isNotEmpty() && merchantName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DarkTeal
                    )
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Confirm",
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 4.dp),
                        tint = Color.White
                    )
                    Text("Create Tasks (${selectedIndices.size})")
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
                    datePickerState.selectedDateMillis?.let {
                        purchaseDate = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.of("UTC")).toLocalDate()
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
    item: com.snapreturn.app.domain.model.ReceiptItem,
    isSelected: Boolean,
    onSelectionChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White, shape = RoundedCornerShape(12.dp))
            .padding(12.dp),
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
                    color = com.snapreturn.app.ui.theme.TaskTileBackground,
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
}

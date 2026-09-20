package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.ui.theme.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSelectionScreen(
    receipt: Receipt,
    onConfirm: (selectedItems: List<ReceiptItem>, merchantName: String, purchaseDate: LocalDate) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    isSubscribed: Boolean = true,
    currentActiveCount: Int = 0,
    maxActiveItems: Int = 10
) {
    var selectedIndices by remember { mutableStateOf(setOf<Int>()) }
    var itemsState by remember { mutableStateOf(receipt.items) }
    var merchantName by remember { mutableStateOf(receipt.merchantName) }
    var purchaseDate by remember { mutableStateOf(receipt.purchaseDate) }
    var dateAdjusted by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val MAX_ACTIVE_ITEMS = maxActiveItems
    val willExceedLimit = currentActiveCount + selectedIndices.size > MAX_ACTIVE_ITEMS
    val showDateWarning = !receipt.isPurchaseDateFound && !dateAdjusted

    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            TealPrimary,
            DarkTeal,
            Color(0xFF0F3A40)
        )
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Items list with header inside scrollable list
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 140.dp)
        ) {
            // 0. LIQUIDGLASS HERO HEADER
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = DarkTeal,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .background(gradientBrush)
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "AI RECEIPT EXTRACTION 🧾",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MintAccent,
                                        letterSpacing = 1.2.sp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Select Items to Track",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Review extracted line items and choose which ones to monitor return deadlines for.",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.75f)
                                    )
                                }

                                Surface(
                                    color = Color.White.copy(alpha = 0.15f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.4f)),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("🛒", fontSize = 22.sp)
                                    }
                                }
                            }

                            Surface(
                                color = Color.White.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Selected Items",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )

                                    Text(
                                        text = "${selectedIndices.size} of ${itemsState.size} Selected",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MintAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1. EDITABLE RECEIPT METADATA CARD
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "RECEIPT DETAILS",
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                            letterSpacing = 0.8.sp
                        )

                        // Editable Merchant Name
                        OutlinedTextField(
                            value = merchantName,
                            onValueChange = { merchantName = it },
                            label = { Text("Merchant Name") },
                            leadingIcon = { Icon(Icons.Default.Storefront, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                                focusedLabelColor = MaterialTheme.colorScheme.primary,
                                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )

                        // Editable Purchase Date Box
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(
                                1.dp,
                                if (showDateWarning) Color(0xFFE11D48) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDatePicker = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.CalendarToday,
                                            contentDescription = "Edit Date",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Purchase Date",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = purchaseDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy")),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "Edit Date",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (showDateWarning) {
                            Text(
                                text = "⚠️ Purchase date not found on receipt. Tap above to adjust.",
                                color = Color(0xFFE11D48),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 2.dp)
                            )
                        }

                        if (!isSubscribed) {
                            val remainingSlots = (MAX_ACTIVE_ITEMS - currentActiveCount).coerceAtLeast(0)
                            Surface(
                                color = Color(0xFFE11D48).copy(alpha = 0.08f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFE11D48).copy(alpha = 0.2f))
                            ) {
                                Text(
                                    text = if (remainingSlots == 0) {
                                        "Free Tier Limit Reached: 0 remaining items available ($currentActiveCount/$MAX_ACTIVE_ITEMS used)."
                                    } else {
                                        "Free Tier: You have $remainingSlots remaining ${if (remainingSlots == 1) "item" else "items"} available to track ($currentActiveCount/$MAX_ACTIVE_ITEMS used)."
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE11D48)
                                )
                            }
                        } else if (willExceedLimit) {
                            Surface(
                                color = Color(0xFFE11D48).copy(alpha = 0.08f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFE11D48).copy(alpha = 0.2f))
                            ) {
                                Text(
                                    text = "Limit Reached: You can track a maximum of $MAX_ACTIVE_ITEMS items at once.",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE11D48)
                                )
                            }
                        }
                    }
                }
            }

            // 2. EXTRACTED ITEMS SECTION HEADER WITH SELECT ALL / DESELECT ALL
            item {
                val isAllSelected = itemsState.isNotEmpty() && selectedIndices.size == itemsState.size
                val isPartiallySelected = selectedIndices.isNotEmpty() && !isAllSelected

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "EXTRACTED ITEMS (${itemsState.size})",
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isPartiallySelected) {
                            TextButton(
                                onClick = { selectedIndices = itemsState.indices.toSet() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    text = "Select All",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                modifier = Modifier.clickable { selectedIndices = emptySet() }
                            ) {
                                Text(
                                    text = "Deselect All",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.clickable {
                                    selectedIndices = if (isAllSelected) {
                                        emptySet()
                                    } else {
                                        itemsState.indices.toSet()
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Checkbox(
                                        checked = isAllSelected,
                                        onCheckedChange = { checked ->
                                            selectedIndices = if (checked) {
                                                itemsState.indices.toSet()
                                            } else {
                                                emptySet()
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = MaterialTheme.colorScheme.primary,
                                            uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.size(18.dp)
                                    )

                                    Text(
                                        text = if (isAllSelected) "Deselect All" else "Select All",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. EXTRACTED ITEMS SECTION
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

        // 3. BOTTOM PRIMARY ACTION CONTAINER
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            shadowElevation = 8.dp,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 110.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Cancel",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cancel", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                Button(
                    onClick = {
                        val selectedItems = itemsState.filterIndexed { index, _ -> selectedIndices.contains(index) }
                        onConfirm(selectedItems, merchantName, purchaseDate)
                    },
                    modifier = Modifier
                        .weight(1.5f)
                        .height(52.dp),
                    enabled = selectedIndices.isNotEmpty() && merchantName.isNotBlank() && (isSubscribed || selectedIndices.size <= MAX_ACTIVE_ITEMS) && !willExceedLimit,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if ((isSubscribed || selectedIndices.size <= MAX_ACTIVE_ITEMS) && !willExceedLimit) MaterialTheme.colorScheme.primary else Color.Gray,
                        contentColor = if ((isSubscribed || selectedIndices.size <= MAX_ACTIVE_ITEMS) && !willExceedLimit) (if (isSystemInDarkTheme()) Color.Black else Color.White) else Color.White
                    )
                ) {
                    val btnText = if (!isSubscribed && selectedIndices.size > MAX_ACTIVE_ITEMS) {
                        "$MAX_ACTIVE_ITEMS ${if (MAX_ACTIVE_ITEMS == 1) "Item" else "Items"} Max"
                    } else if (willExceedLimit) {
                        "Max Reached"
                    } else {
                        "Track (${selectedIndices.size})"
                    }
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Confirm",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(btnText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = purchaseDate.atStartOfDay(java.time.ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        val datePickerColors = DatePickerDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surface,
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

                        itemsState = itemsState.map { item ->
                            val newReturnDeadline = if ((item.returnPolicyDays ?: -1) >= 0) {
                                newDate.plusDays(item.returnPolicyDays!!.toLong())
                            } else {
                                null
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
    item: ReceiptItem,
    purchaseDate: LocalDate,
    isSelected: Boolean,
    onSelectionChanged: (Boolean) -> Unit,
    onItemUpdated: (ReceiptItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        ),
        shadowElevation = if (isSelected) 2.dp else 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.itemName,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = CurrencyFormatter.format(item.totalPrice, item.currency),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = item.category,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        val deadlineText = if ((item.returnPolicyDays ?: -1) >= 0 && item.returnDeadlineDate != null) {
                            "⏱️ Return by ${item.returnDeadlineDate!!.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                        } else {
                            "Return window unknown"
                        }

                        Text(
                            text = deadlineText,
                            fontSize = 11.sp,
                            color = if ((item.returnPolicyDays ?: -1) >= 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Store Protection Plan (if found on receipt) or Auto-Tracked Manufacturer Warranty Badge
            val storeLayer = item.coverageLayers.find { it.type == com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN }
            val hasStorePlanOnReceipt = item.warrantyType == "STORE_PLAN" ||
                storeLayer != null ||
                item.notes?.contains("Covered by", ignoreCase = true) == true
            val mfrLayer = item.coverageLayers.find { it.type == com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED }

            if (hasStorePlanOnReceipt) {
                var showCustomDialog by remember { mutableStateOf(false) }
                val isStorePlanTracked = item.hasWarranty && item.warrantyType == "STORE_PLAN" && storeLayer != null
                val storeMonths = storeLayer?.durationMonths ?: if (item.warrantyMonths > 0) item.warrantyMonths else 24

                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("🛡️", fontSize = 14.sp)
                                Spacer(modifier = Modifier.width(6.dp))
                                val displayPlanTitle = storeLayer?.providerName.takeIf { !it.isNullOrBlank() }
                                    ?: if (item.merchantName.contains("Apple", ignoreCase = true)) "AppleCare+" else "Store Protection Plan"
                                Text(
                                    text = displayPlanTitle,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "From Receipt",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = isStorePlanTracked,
                                onCheckedChange = { checked ->
                                    val newMonths = if (storeMonths > 0) storeMonths else 24
                                    val hasMfr = item.coverageLayers.any { it.type == com.davidkirsch.snapreturn.domain.model.CoverageType.MANUFACTURER_LIMITED }

                                    if (checked) {
                                        val planName = storeLayer?.providerName.takeIf { !it.isNullOrBlank() }
                                            ?: if (item.merchantName.contains("Apple", ignoreCase = true)) "AppleCare+" else "${item.merchantName} Protection Plan"

                                        val newStoreLayer = com.davidkirsch.snapreturn.domain.model.CoverageLayer(
                                            type = com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN,
                                            providerName = planName,
                                            durationMonths = newMonths,
                                            startDateString = purchaseDate.toString(),
                                            expiryDateString = purchaseDate.plusMonths(newMonths.toLong()).toString(),
                                            coversAccidental = true,
                                            requirements = listOf("Original Receipt", "Serial Number"),
                                            claimSteps = listOf("Visit service desk or contact support", "Present proof of purchase"),
                                            coveredSummary = "Covers accidental damage, drops, liquid spills, screen repairs, and hardware defects.",
                                            exclusionsSummary = "Excludes loss, theft, and intentional damage."
                                        )
                                        val updatedLayers = item.coverageLayers.filter { it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN } + newStoreLayer

                                        onItemUpdated(item.copy(
                                            hasWarranty = true,
                                            warrantyType = "STORE_PLAN",
                                            warrantyMonths = newMonths,
                                            warrantyExpiryDateString = purchaseDate.plusMonths(newMonths.toLong()).toString(),
                                            warrantyProviderName = planName,
                                            coverageLayers = updatedLayers
                                        ))
                                    } else {
                                        val updatedLayers = item.coverageLayers.filter { it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN }
                                        onItemUpdated(item.copy(
                                            hasWarranty = hasMfr,
                                            warrantyType = if (hasMfr) "MANUFACTURER" else null,
                                            warrantyMonths = if (hasMfr) (mfrLayer?.durationMonths ?: 0) else 0,
                                            warrantyExpiryDateString = if (hasMfr) mfrLayer?.expiryDateString else null,
                                            warrantyProviderName = if (hasMfr) (mfrLayer?.providerName ?: item.brand ?: item.merchantName) else null,
                                            coverageLayers = updatedLayers
                                        ))
                                    }
                                },
                                modifier = Modifier.size(20.dp),
                                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))

                            Text(
                                text = if (storeMonths >= 12 && storeMonths % 12 == 0) {
                                    val yrs = storeMonths / 12
                                    "Track $yrs-Year Store Protection Plan"
                                } else {
                                    "Track $storeMonths-Month Store Protection Plan"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (isStorePlanTracked) {
                            val expiryDate = purchaseDate.plusMonths(storeMonths.toLong())
                            Text(
                                "Expires: ${expiryDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 28.dp)
                            )

                            Row(
                                modifier = Modifier.padding(start = 28.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WarrantyChip("1 Yr", storeMonths == 12) {
                                    updateStoreWarrantyDuration(12, item, purchaseDate, onItemUpdated)
                                }
                                WarrantyChip("2 Yrs", storeMonths == 24) {
                                    updateStoreWarrantyDuration(24, item, purchaseDate, onItemUpdated)
                                }
                                val isCustom = storeMonths != 12 && storeMonths != 24
                                WarrantyChip(
                                    label = if (isCustom && storeMonths > 0) {
                                        if (storeMonths % 12 == 0) "${storeMonths / 12} Yrs" else "$storeMonths Mo"
                                    } else "Custom",
                                    selected = isCustom
                                ) {
                                    showCustomDialog = true
                                }
                            }
                        }

                        if (showCustomDialog) {
                            CustomWarrantyDialog(
                                initialMonths = storeMonths,
                                onDismiss = { showCustomDialog = false },
                                onConfirm = { months ->
                                    updateStoreWarrantyDuration(months, item, purchaseDate, onItemUpdated)
                                    showCustomDialog = false
                                }
                            )
                        }
                    }
                }
            } else if (mfrLayer != null && mfrLayer.durationMonths > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("🛡️", fontSize = 14.sp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Manufacturer Warranty Auto-Tracked",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val yrs = if (mfrLayer.durationMonths >= 12 && mfrLayer.durationMonths % 12 == 0) {
                                "${mfrLayer.durationMonths / 12}-Year"
                            } else {
                                "${mfrLayer.durationMonths}-Month"
                            }
                            Text(
                                text = "$yrs policy from (${mfrLayer.providerName})",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) (if (isSystemInDarkTheme()) Color.Black else Color.White) else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

private fun updateStoreWarrantyDuration(
    months: Int,
    item: ReceiptItem,
    purchaseDate: LocalDate,
    onItemUpdated: (ReceiptItem) -> Unit
) {
    val updatedLayers = item.coverageLayers.map { layer ->
        if (layer.type == com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN) {
            layer.copy(durationMonths = months, expiryDateString = purchaseDate.plusMonths(months.toLong()).toString())
        } else layer
    }
    
    onItemUpdated(item.copy(
        warrantyType = "STORE_PLAN",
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
        shape = RoundedCornerShape(24.dp),
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Custom Warranty Duration", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column {
                Text("Enter length of warranty protection:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = { if (it.all { char -> char.isDigit() }) textValue = it },
                        modifier = Modifier.width(100.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                            .padding(4.dp)
                    ) {
                        Text(
                            "Years",
                            modifier = Modifier
                                .background(if (unitIsYears) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { unitIsYears = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            color = if (unitIsYears) (if (isSystemInDarkTheme()) Color.Black else Color.White) else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Months",
                            modifier = Modifier
                                .background(if (!unitIsYears) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { unitIsYears = false }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            color = if (!unitIsYears) (if (isSystemInDarkTheme()) Color.Black else Color.White) else MaterialTheme.colorScheme.onSurfaceVariant,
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
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = if (isSystemInDarkTheme()) Color.Black else Color.White
                )
            ) {
                Text("Confirm", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun ItemSelectionScreenPreview() {
    SnapReturnTheme {
        ItemSelectionScreen(
            receipt = Receipt(
                merchantName = "Best Buy",
                purchaseDateString = LocalDate.now().toString(),
                isPurchaseDateFound = true,
                items = listOf(
                    ReceiptItem(
                        itemName = "Wireless Headphones",
                        totalPrice = 199.99,
                        currency = "USD",
                        returnPolicyDays = 15,
                        purchaseDateString = LocalDate.now().toString(),
                        returnDeadlineDateString = LocalDate.now().plusDays(15).toString()
                    ),
                    ReceiptItem(
                        itemName = "USB-C Charging Cable",
                        totalPrice = 19.99,
                        currency = "USD",
                        returnPolicyDays = 30,
                        purchaseDateString = LocalDate.now().toString(),
                        returnDeadlineDateString = LocalDate.now().plusDays(30).toString()
                    )
                )
            ),
            onConfirm = { _, _, _ -> },
            onCancel = {}
        )
    }
}

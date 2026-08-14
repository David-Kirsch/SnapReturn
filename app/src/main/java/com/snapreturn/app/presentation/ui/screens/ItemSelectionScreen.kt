package com.snapreturn.app.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import java.time.format.DateTimeFormatter

/**
 * ItemSelectionScreen - Allows user to select which receipt items to create tasks for
 */
@Composable
fun ItemSelectionScreen(
    receipt: Receipt,
    onConfirm: (selectedIndices: Set<Int>, merchantName: String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedIndices by remember { mutableStateOf(setOf<Int>()) }
    var merchantName by remember { mutableStateOf(receipt.merchantName) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF5F5F5))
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
                    color = Color(0xFF333333)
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
                        focusedBorderColor = Color(0xFF287983),
                        focusedLabelColor = Color(0xFF287983)
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Purchase Date: ${receipt.purchaseDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}",
                    fontSize = 12.sp,
                    color = Color(0xFF888888)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Select items you want to create tasks for:",
                    fontSize = 13.sp,
                    color = Color(0xFF666666),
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
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color(0xFF666666)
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
                    onClick = { onConfirm(selectedIndices, merchantName) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    enabled = selectedIndices.isNotEmpty() && merchantName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF287983)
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
                checkedColor = Color(0xFF287983)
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
                    color = Color(0xFF333333),
                    modifier = Modifier.weight(1f)
                )
                
                Surface(
                    color = Color(0xFFEBF3F5),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = item.category,
                        fontSize = 10.sp,
                        color = Color(0xFF287983),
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
                color = if (item.returnPolicyDays >= 0) Color(0xFF999999) else Color(0xFF287983),
                fontWeight = if (item.returnPolicyDays >= 0) FontWeight.Normal else FontWeight.Medium
            )
        }
    }
}

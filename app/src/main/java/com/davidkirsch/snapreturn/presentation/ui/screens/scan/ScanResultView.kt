package com.davidkirsch.snapreturn.presentation.ui.screens.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.davidkirsch.snapreturn.ui.theme.AppTextStyles
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.domain.model.Receipt

@Composable
fun ScanResultView(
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
            style = AppTextStyles.ScreenHeader,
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
                    style = AppTextStyles.TitleLabel,
                    color = Color(0xFF999999)
                )
                Text(
                    text = receipt.merchantName,
                    style = AppTextStyles.TitleLabel,
                    color = Color.White,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // Items
        Text(
            text = "Items (${receipt.items.size})",
            modifier = Modifier.padding(start = 16.dp, top = 8.dp),
            style = AppTextStyles.TitleLabel,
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
                            style = AppTextStyles.Body,
                            color = Color.White,
                            maxLines = 1
                        )
                        Text(
                            text = "Returns by: ${item.returnDeadlineDate}",
                            style = AppTextStyles.Caption,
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
                onClick = {
                    android.util.Log.d("ScanResultView", "Confirm button clicked")
                    onConfirm()
                },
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

package com.snapreturn.app.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.snapreturn.app.domain.model.ReceiptItem
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarrantyDetailScreen(
    item: ReceiptItem,
    onExportReceipt: () -> Unit,
    onOpenSupportUrl: (String) -> Unit,
    onUpdateSerialNumber: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val today = LocalDate.now()
    val expiry = item.warrantyExpiryDate ?: item.purchaseDate.plusMonths(item.warrantyMonths.toLong())
    val totalDays = ChronoUnit.DAYS.between(item.purchaseDate, expiry).coerceAtLeast(1)
    val daysRemaining = ChronoUnit.DAYS.between(today, expiry).coerceAtLeast(0)
    val progress = (daysRemaining.toFloat() / totalDays.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF6F8F7))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Compact Header with Back Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color(0xFF154E56)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Warranty Passport",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF154E56)
                )
            }
            // 1. Header Item Summary
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = item.itemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Purchased on ${item.purchaseDate} at ${item.merchantName} • $${String.format(java.util.Locale.US, "%.2f", item.totalPrice)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF6B7280)
                    )
                }
            }

            // 2. Warranty Status Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Coverage Status", fontWeight = FontWeight.SemiBold, color = Color(0xFF154E56))
                        Surface(
                            shape = CircleShape,
                            color = if (daysRemaining > 30) Color(0xFFE8F8F0) else Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = if (daysRemaining > 0) "$daysRemaining Days Left" else "Expired",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (daysRemaining > 30) Color(0xFF154E56) else Color(0xFF92400E)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = Color(0xFF154E56),
                        trackColor = Color(0xFFE5E7EB)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Expires on $expiry", style = MaterialTheme.typography.bodySmall, color = Color(0xFF6B7280))

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color(0xFFF3F4F6))

                    Text("Plan Type: ${item.warrantyType?.replace('_', ' ') ?: "MANUFACTURER"}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("✓ ${item.warrantyCoverageSummary}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF047857))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("✕ ${item.warrantyExclusions}", style = MaterialTheme.typography.bodySmall, color = Color(0xFFB91C1C))
                }
            }

            // 3. Serial Number Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Serial Number", fontWeight = FontWeight.SemiBold, color = Color(0xFF154E56))
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Local state for snappy typing without waiting for DB loop
                    var serialText by remember { mutableStateOf(item.serialNumber ?: "") }
                    
                    OutlinedTextField(
                        value = serialText,
                        onValueChange = { 
                            serialText = it
                            onUpdateSerialNumber(it)
                        },
                        placeholder = { Text("Enter serial number") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                }
            }

            // 4. Action Toolkit Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Claim Toolkit", fontWeight = FontWeight.SemiBold, color = Color(0xFF154E56))

                    Button(
                        onClick = onExportReceipt,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF154E56)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Export Proof of Purchase")
                    }

                    if (!item.supportUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onOpenSupportUrl(item.supportUrl) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Start Claim Online")
                        }
                    }
                }
            }
        }
    }
}

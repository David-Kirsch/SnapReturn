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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapreturn.app.domain.model.ReceiptItem
import com.snapreturn.app.ui.theme.DarkTeal
import com.snapreturn.app.ui.theme.MintAccent
import com.snapreturn.app.ui.theme.TextDarkGrey
import com.snapreturn.app.ui.theme.TextMutedGrey
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Composable
fun WarrantyDetailScreen(
    item: ReceiptItem,
    onExportReceipt: () -> Unit,
    onOpenSupportUrl: (String) -> Unit,
    onCallPhone: (String) -> Unit,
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = DarkTeal)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Warranty Passport",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = DarkTeal
                )
            }

            // 1. Status & Coverage Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = item.itemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextDarkGrey)
                            Text(text = "Provider: ${item.warrantyProviderName ?: item.merchantName}", fontSize = 13.sp, color = TextMutedGrey)
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (daysRemaining > 30) Color(0xFFE8F8F0) else Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = if (daysRemaining > 0) "$daysRemaining Days Left" else "Expired",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (daysRemaining > 30) DarkTeal else Color(0xFF92400E)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = DarkTeal,
                        trackColor = Color(0xFFE5E7EB)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Coverage active: ${item.purchaseDate} → ${expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}",
                        fontSize = 12.sp,
                        color = TextMutedGrey
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = Color(0xFFF3F4F6))

                    // Specific Covered vs Excluded
                    if (!item.whatIsCovered.isNullOrBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF047857), modifier = Modifier.size(16.dp))
                            Text(text = item.whatIsCovered, fontSize = 12.sp, color = Color(0xFF047857), lineHeight = 17.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    if (!item.whatIsExcluded.isNullOrBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Cancel, null, tint = Color(0xFFB91C1C), modifier = Modifier.size(16.dp))
                            Text(text = item.whatIsExcluded, fontSize = 12.sp, color = Color(0xFFB91C1C), lineHeight = 17.sp)
                        }
                    }
                }
            }

            // 2. What You Need for the Claim
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("What You Need to File", fontWeight = FontWeight.Bold, color = DarkTeal, fontSize = 15.sp)

                    // Serial Number Field
                    Column {
                        Text("1. Device Serial Number", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextDarkGrey)
                        Spacer(modifier = Modifier.height(6.dp))
                        var serialText by remember { mutableStateOf(item.serialNumber ?: "") }
                        OutlinedTextField(
                            value = serialText,
                            onValueChange = {
                                serialText = it
                                onUpdateSerialNumber(it)
                            },
                            placeholder = { Text("e.g. S/N from box or device setting") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )
                    }

                    // Export Proof of Purchase Button
                    Column {
                        Text("2. Proof of Purchase", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextDarkGrey)
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = onExportReceipt,
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DarkTeal),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Export Receipt as PDF / Image")
                        }
                    }
                }
            }

            // 3. How to File (Step-by-Step)
            if (item.claimSteps.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("How to File a Claim", fontWeight = FontWeight.Bold, color = DarkTeal, fontSize = 15.sp)

                        item.claimSteps.forEachIndexed { index, step ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                Surface(
                                    shape = CircleShape,
                                    color = MintAccent.copy(alpha = 0.3f),
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("${index + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkTeal)
                                    }
                                }
                                Text(step, fontSize = 13.sp, color = TextDarkGrey, lineHeight = 18.sp, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 4. Official Contact Actions
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Official Support Channels", fontWeight = FontWeight.Bold, color = DarkTeal, fontSize = 15.sp)

                    if (!item.claimPortalUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onOpenSupportUrl(item.claimPortalUrl!!) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DarkTeal)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = DarkTeal, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Official Support Portal", color = DarkTeal, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (!item.supportPhone.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onCallPhone(item.supportPhone!!) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFE5E7EB))
                        ) {
                            Icon(Icons.Default.Phone, null, tint = TextDarkGrey, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Call Support (${item.supportPhone})", color = TextDarkGrey)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

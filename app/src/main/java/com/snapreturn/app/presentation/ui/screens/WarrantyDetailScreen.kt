package com.snapreturn.app.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import com.snapreturn.app.domain.model.*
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
    onUpdateSerialNumber: (String) -> Unit
) {
    val today = LocalDate.now()
    val coverageStatus = item.determineActiveCoverage(today)
    
    // Find the primary layer for action buttons
    val primaryLayer = when (coverageStatus) {
        is CoverageStatus.PrimaryStorePlanActive -> item.coverageLayers.find { it.type == CoverageType.STORE_PROTECTION_PLAN }
        is CoverageStatus.ManufacturerWarrantyActive -> item.coverageLayers.find { it.type == CoverageType.MANUFACTURER_LIMITED }
        is CoverageStatus.CreditCardExtendedActive -> item.coverageLayers.find { it.type == CoverageType.CREDIT_CARD_EXTENDED }
        else -> null
    }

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
            Spacer(modifier = Modifier.height(8.dp))
            
            // 0. Item Header Summary
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(text = item.itemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextDarkGrey)
                    Text(
                        text = "Purchased: ${item.purchaseDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))} at ${item.merchantName} • $${String.format(java.util.Locale.US, "%.2f", item.totalPrice)}",
                        fontSize = 13.sp,
                        color = TextMutedGrey
                    )
                }
            }

            // 1. SMART COVERAGE ADVISOR
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("🛡️ ACTIVE PRIMARY COVERAGE", fontWeight = FontWeight.ExtraBold, color = DarkTeal, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(12.dp))

                    when (coverageStatus) {
                        is CoverageStatus.StoreReturnWindowActive -> {
                            CoverageHeader("Retailer Return Window", "Active", Color(0xFF047857))
                            Text("You are still within the standard store return window. Always try a store return/exchange first for instant resolution.", fontSize = 13.sp, color = TextDarkGrey)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Window Ends: ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFE11D48))
                        }
                        is CoverageStatus.PrimaryStorePlanActive -> {
                            val layer = item.coverageLayers.find { it.type == CoverageType.STORE_PROTECTION_PLAN }
                            CoverageHeader(layer?.providerName ?: "Paid Protection Plan", "Active", Color(0xFF047857))
                            val days = ChronoUnit.DAYS.between(today, coverageStatus.expiry)
                            Text("Status: Active ($days Days Left • Expires ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM yyyy"))})", fontSize = 13.sp, color = TextMutedGrey)
                            
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("✓ Covers: Drops, spills, battery, and hardware failure", fontSize = 12.sp, color = Color(0xFF047857), fontWeight = FontWeight.Medium)
                            Text("📍 Claim At: ${item.merchantName} Service Desk or online portal", fontSize = 12.sp, color = TextDarkGrey)
                        }
                        is CoverageStatus.ManufacturerWarrantyActive -> {
                            val layer = item.coverageLayers.find { it.type == CoverageType.MANUFACTURER_LIMITED }
                            CoverageHeader(layer?.providerName ?: "Manufacturer Warranty", "Active", Color(0xFF047857))
                            val days = ChronoUnit.DAYS.between(today, coverageStatus.expiry)
                            Text("Status: Active ($days Days Left • Expires ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))})", fontSize = 13.sp, color = TextMutedGrey)
                            
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("✓ Covers: Internal hardware failure, mechanical defects", fontSize = 12.sp, color = Color(0xFF047857), fontWeight = FontWeight.Medium)
                            Text("✕ Excludes: Accidental damage (drops/spills), cosmetic wear", fontSize = 12.sp, color = Color(0xFFB91C1C))
                        }
                        is CoverageStatus.CreditCardExtendedActive -> {
                            CoverageHeader(coverageStatus.provider, "Active", Color(0xFF047857))
                            Text("Your credit card's extended warranty is now active. This year-2 protection usually requires proof that the manufacturer warranty has expired.", fontSize = 12.sp, color = TextDarkGrey)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Expires: ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = DarkTeal)
                        }
                        CoverageStatus.Expired -> {
                            CoverageHeader("Coverage Expired", "Ended", Color.Gray)
                            Text("All known warranty and return windows for this item have concluded.", fontSize = 13.sp, color = TextMutedGrey)
                        }
                    }

                    if (item.coverageLayers.size > 1) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color(0xFFF3F4F6))
                        Text("OTHER COVERAGE LAYERS", fontWeight = FontWeight.ExtraBold, color = TextMutedGrey, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        item.coverageLayers.forEach { layer ->
                            // Don't show the primary layer again
                            val isPrimary = when(coverageStatus) {
                                is CoverageStatus.PrimaryStorePlanActive -> layer.type == CoverageType.STORE_PROTECTION_PLAN
                                is CoverageStatus.ManufacturerWarrantyActive -> layer.type == CoverageType.MANUFACTURER_LIMITED
                                is CoverageStatus.CreditCardExtendedActive -> layer.type == CoverageType.CREDIT_CARD_EXTENDED
                                else -> false
                            }
                            if (!isPrimary) {
                                val status = if (today.isBefore(layer.startDate)) "[ Queued ]" 
                                             else if (today.isAfter(layer.expiryDate)) "[ Expired ]"
                                             else "[ Overlapped ]"
                                
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${layer.durationMonths / 12}-Yr ${layer.providerName}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextDarkGrey)
                                        val subtitle = when(layer.type) {
                                            CoverageType.CREDIT_CARD_EXTENDED -> "(Activates after OEM expires)"
                                            CoverageType.MANUFACTURER_LIMITED -> "(${item.merchantName} handles repairs faster)"
                                            else -> ""
                                        }
                                        if (subtitle.isNotEmpty()) Text(subtitle, fontSize = 11.sp, color = TextMutedGrey)
                                    }
                                    Text(status, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (status == "[ Queued ]") DarkTeal else TextMutedGrey)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                            }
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
            val currentSteps = primaryLayer?.claimSteps ?: item.claimSteps
            if (currentSteps.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("How to File a Claim", fontWeight = FontWeight.Bold, color = DarkTeal, fontSize = 15.sp)

                        currentSteps.forEachIndexed { index, step ->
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
            val portalUrl = primaryLayer?.claimPortalUrl ?: item.claimPortalUrl
            val phone = primaryLayer?.supportPhone ?: item.supportPhone
            
            if (!portalUrl.isNullOrBlank() || !phone.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Official Support Channels", fontWeight = FontWeight.Bold, color = DarkTeal, fontSize = 15.sp)

                        if (!portalUrl.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { onOpenSupportUrl(portalUrl) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DarkTeal)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = DarkTeal, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open Official Support Portal", color = DarkTeal, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (!phone.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { onCallPhone(phone) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFE5E7EB))
                            ) {
                                Icon(Icons.Default.Phone, null, tint = TextDarkGrey, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Call Support ($phone)", color = TextDarkGrey)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun CoverageHeader(title: String, status: String, statusColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextDarkGrey, modifier = Modifier.weight(1f))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = statusColor.copy(alpha = 0.1f)
        ) {
            Text(
                text = status,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = statusColor
            )
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
}

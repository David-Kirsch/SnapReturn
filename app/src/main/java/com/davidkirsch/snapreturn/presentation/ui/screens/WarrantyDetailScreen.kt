package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.domain.model.*
import com.davidkirsch.snapreturn.ui.theme.DarkTeal
import com.davidkirsch.snapreturn.ui.theme.MintAccent
import com.davidkirsch.snapreturn.ui.theme.TextDarkGrey
import com.davidkirsch.snapreturn.ui.theme.TextMutedGrey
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
    onToggleCreditCardCoverage: ((Boolean) -> Unit)? = null,
    onLookupWarranty: (() -> Unit)? = null,
    isSearching: Boolean = false
) {
    val today = LocalDate.now()
    
    val isCreditCardPayment = remember(item.paymentMethod) {
        val method = item.paymentMethod?.uppercase() ?: ""
        method.contains("VISA") || 
        method.contains("MASTERCARD") || 
        method.contains("MASTER CARD") ||
        method.contains("AMEX") || 
        method.contains("AMERICAN EXPRESS") ||
        method.contains("DISCOVER") ||
        method.contains("CREDIT")
    }

    val isEligibleCategory = remember(item.category) {
        item.category.lowercase() in listOf("electronics", "home", "jewelry", "accessories")
    }
    
    val showCreditCardOptIn = isCreditCardPayment && isEligibleCategory

    val hasCardCoverage = remember(item) {
        item.coverageLayers.any { it.type == CoverageType.CREDIT_CARD_EXTENDED }
    }

    val displayItem = remember(item, hasCardCoverage) {
        if (!hasCardCoverage) {
            item.copy(coverageLayers = item.coverageLayers.filter { it.type != CoverageType.CREDIT_CARD_EXTENDED && it.type != CoverageType.CREDIT_CARD_PURCHASE_PROTECTION })
        } else if (item.coverageLayers.none { it.type == CoverageType.CREDIT_CARD_EXTENDED }) {
            val primaryMonths = maxOf(item.warrantyMonths, 12)
            val cardStart = item.purchaseDate.plusMonths(primaryMonths.toLong())
            val cardLayer = CoverageLayer(
                type = CoverageType.CREDIT_CARD_EXTENDED,
                providerName = "Credit Card Extended Protection",
                durationMonths = 12,
                startDateString = cardStart.toString(),
                expiryDateString = cardStart.plusMonths(12).toString(),
                claimPortalUrl = null,
                supportPhone = null,
                coversAccidental = false,
                requirements = listOf("Itemized Store Receipt", "Monthly Credit Card Statement", "Original Manufacturer Warranty Terms"),
                claimSteps = listOf("Obtain manufacturer repair/denial estimate", "Export proof of purchase from SnapReturn", "Submit claim via your card issuer portal"),
                coveredSummary = "Extends original OEM warranty by +1 Year",
                exclusionsSummary = "Excludes accidental drops, liquid damage, and loss"
            )
            item.copy(coverageLayers = item.coverageLayers + cardLayer)
        } else {
            item
        }
    }

    val calculatedLayers = remember(displayItem) { displayItem.getCalculatedCoverageLayers() }
    val coverageStatus = remember(displayItem, today) { displayItem.determineActiveCoverage(today) }

    val primaryLayer = when (coverageStatus) {
        is CoverageStatus.PrimaryStorePlanActive -> calculatedLayers.find { it.type == CoverageType.STORE_PROTECTION_PLAN }
        is CoverageStatus.ManufacturerWarrantyActive -> calculatedLayers.find { it.type == CoverageType.MANUFACTURER_LIMITED }
        is CoverageStatus.CreditCardExtendedActive -> calculatedLayers.find { it.type == CoverageType.CREDIT_CARD_EXTENDED }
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
                    Text(
                        text = item.itemName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDarkGrey
                    )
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
                            Text(
                                "You are still within the standard store return window. Always try a store return/exchange first for instant resolution.",
                                fontSize = 13.sp,
                                color = TextDarkGrey
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Window Ends: ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFFE11D48)
                            )
                        }
                        is CoverageStatus.PrimaryStorePlanActive -> {
                            val layer = calculatedLayers.find { it.type == CoverageType.STORE_PROTECTION_PLAN }
                            CoverageHeader(layer?.providerName ?: "Paid Protection Plan", "Active", Color(0xFF047857))
                            val days = ChronoUnit.DAYS.between(today, coverageStatus.expiry).coerceAtLeast(0)
                            Text(
                                "Status: Active ($days Days Left • Expires ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))})",
                                fontSize = 13.sp,
                                color = TextMutedGrey
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("✓ Covers: Drops, spills, battery, and hardware failure", fontSize = 12.sp, color = Color(0xFF047857), fontWeight = FontWeight.Medium)
                            Text("📍 Claim At: ${item.merchantName} Service Desk or online portal", fontSize = 12.sp, color = TextDarkGrey)
                        }
                        is CoverageStatus.ManufacturerWarrantyActive -> {
                            CoverageHeader(coverageStatus.provider, "Active", Color(0xFF047857))
                            val days = ChronoUnit.DAYS.between(today, coverageStatus.expiry).coerceAtLeast(0)
                            Text(
                                "Status: Active ($days Days Left • Expires ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))})",
                                fontSize = 13.sp,
                                color = TextMutedGrey
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            val currentLayer = calculatedLayers.find { it.type == CoverageType.MANUFACTURER_LIMITED }
                            val covered = (currentLayer?.coveredSummary ?: item.whatIsCovered ?: "").trim()
                            val excluded = (currentLayer?.exclusionsSummary ?: item.whatIsExcluded ?: "").trim()

                            if (covered.isNotEmpty()) {
                                Text("✓ Covers: $covered", fontSize = 12.sp, color = Color(0xFF047857), fontWeight = FontWeight.Medium)
                            }
                            if (excluded.isNotEmpty()) {
                                Text("✕ Excludes: $excluded", fontSize = 12.sp, color = Color(0xFFB91C1C))
                            }
                        }
                        is CoverageStatus.CreditCardExtendedActive -> {
                            CoverageHeader(coverageStatus.provider, "Active", Color(0xFF047857))
                            Text(
                                "Your credit card's extended warranty is now active. This coverage extends the manufacturer warranty and requires proof that the original OEM warranty has expired.",
                                fontSize = 12.sp,
                                color = TextDarkGrey
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Expires: ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = DarkTeal
                            )
                        }
                        CoverageStatus.Returned -> {
                            CoverageHeader("Item Returned", "Completed", Color(0xFF047857))
                            Text("This item has been marked as returned. Coverage tracking is no longer active.", fontSize = 13.sp, color = TextMutedGrey)
                        }
                        CoverageStatus.Expired -> {
                            CoverageHeader("Coverage Expired", "Ended", Color.Gray)
                            Text("All known warranty and return windows for this item have concluded.", fontSize = 13.sp, color = TextMutedGrey)
                        }
                    }

                    // On-demand AI Warranty Lookup
                    if (!item.hasWarranty || item.coverageLayers.none { it.type == CoverageType.MANUFACTURER_LIMITED }) {
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = { if (!isSearching) onLookupWarranty?.invoke() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DarkTeal.copy(alpha = 0.2f)),
                            enabled = !isSearching
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = DarkTeal,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Searching Official Data...", fontSize = 12.sp, color = DarkTeal, fontWeight = FontWeight.Bold)
                            } else {
                                Text("🔎 Missing Warranty Info? Search Official Coverage", fontSize = 12.sp, color = DarkTeal, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (calculatedLayers.size > 1) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color(0xFFF3F4F6))
                        Text("OTHER COVERAGE LAYERS", fontWeight = FontWeight.ExtraBold, color = TextMutedGrey, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(12.dp))

                        calculatedLayers.forEach { layer ->
                            val isPrimary = when (coverageStatus) {
                                is CoverageStatus.PrimaryStorePlanActive -> layer.type == CoverageType.STORE_PROTECTION_PLAN
                                is CoverageStatus.ManufacturerWarrantyActive -> layer.type == CoverageType.MANUFACTURER_LIMITED
                                is CoverageStatus.CreditCardExtendedActive -> layer.type == CoverageType.CREDIT_CARD_EXTENDED
                                is CoverageStatus.StoreReturnWindowActive -> layer.type == CoverageType.RETAILER_RETURN
                                else -> false
                            }

                            if (!isPrimary) {
                                val status = when {
                                    today.isBefore(layer.startDate) -> "[ Queued ]"
                                    today.isAfter(layer.expiryDate) -> "[ Expired ]"
                                    else -> "[ Overlapped ]"
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        val yearLabel = if (layer.durationMonths >= 12) "${layer.durationMonths / 12}-Yr " else ""
                                        Text(
                                            "$yearLabel${layer.providerName}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDarkGrey
                                        )
                                        val subtitle = when (layer.type) {
                                            CoverageType.CREDIT_CARD_EXTENDED -> "Activates ${layer.startDate.format(DateTimeFormatter.ofPattern("MMM yyyy"))}"
                                            CoverageType.MANUFACTURER_LIMITED -> "${item.merchantName} handles repairs faster"
                                            CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> "Covers early damage & theft"
                                            CoverageType.RETAILER_RETURN -> "Return window ended"
                                            else -> ""
                                        }
                                        if (subtitle.isNotEmpty()) {
                                            Text(subtitle, fontSize = 11.sp, color = TextMutedGrey)
                                        }
                                    }
                                    Text(
                                        text = status,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (status == "[ Queued ]") DarkTeal else TextMutedGrey
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }

            // 2. Optional Credit Card Extension Opt-In Card
            if (showCreditCardOptIn) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = DarkTeal.copy(alpha = 0.1f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.CreditCard, contentDescription = null, tint = DarkTeal, modifier = Modifier.size(20.dp))
                                }
                            }
                            Column {
                                val cardBrand = remember(item.paymentMethod) {
                                    val method = item.paymentMethod?.uppercase() ?: ""
                                    when {
                                        method.contains("VISA") -> "Visa"
                                        method.contains("MASTERCARD") -> "Mastercard"
                                        method.contains("AMEX") -> "Amex"
                                        method.contains("DISCOVER") -> "Discover"
                                        else -> "Rewards"
                                    }
                                }
                                Text("Paid with $cardBrand Credit Card?", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextDarkGrey)
                                Text("Add +1 Year Extended Warranty", fontSize = 11.sp, color = TextMutedGrey)
                            }
                        }
                        Switch(
                            checked = hasCardCoverage,
                            onCheckedChange = { checked ->
                                onToggleCreditCardCoverage?.invoke(checked)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = DarkTeal
                            )
                        )
                    }
                }
            }

            // 3. What You Need for the Claim
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("What You Need to File", fontWeight = FontWeight.Bold, color = DarkTeal, fontSize = 15.sp)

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
                            placeholder = { Text("e.g. S/N from box or device settings") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )
                    }

                    Column {
                        Text("2. Proof of Purchase", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextDarkGrey)
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = onExportReceipt,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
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

            // 4. How to File (Step-by-Step)
            val currentSteps = primaryLayer?.claimSteps?.ifEmpty { null } ?: item.claimSteps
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

            // 5. Official Contact Actions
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
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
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
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFE5E7EB))
                            ) {
                                Icon(Icons.Default.Phone, null, tint = TextDarkGrey, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (phone.contains("(")) "Call $phone" else "Call Support ($phone)",
                                    color = TextDarkGrey
                                )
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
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
        is CoverageStatus.StoreReturnWindowActive -> calculatedLayers.find { it.type == CoverageType.RETAILER_RETURN }
        is CoverageStatus.PrimaryStorePlanActive -> calculatedLayers.find { it.type == CoverageType.STORE_PROTECTION_PLAN }
        is CoverageStatus.ManufacturerWarrantyActive -> calculatedLayers.find { it.type == CoverageType.MANUFACTURER_LIMITED }
        is CoverageStatus.CreditCardExtendedActive -> calculatedLayers.find { it.type == CoverageType.CREDIT_CARD_EXTENDED }
        else -> calculatedLayers.find { it.type == CoverageType.RETAILER_RETURN }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // 0. Item Header Summary
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = item.itemName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Purchased: ${item.purchaseDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))} at ${item.merchantName} • $${String.format(java.util.Locale.US, "%.2f", item.totalPrice)}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. SMART COVERAGE ADVISOR
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("🛡️ ACTIVE PRIMARY COVERAGE", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(12.dp))

                    when (coverageStatus) {
                        is CoverageStatus.StoreReturnWindowActive -> {
                            CoverageHeader("Retailer Return Window", "Active", Color(0xFF047857))
                            Text(
                                "You are still within the standard store return window. Always try a store return/exchange first for instant resolution.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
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
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("✓ Covers: Drops, spills, battery, and hardware failure", fontSize = 12.sp, color = Color(0xFF047857), fontWeight = FontWeight.Medium)
                            Text("📍 Claim At: ${item.merchantName} Service Desk or online portal", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                        is CoverageStatus.ManufacturerWarrantyActive -> {
                            CoverageHeader(coverageStatus.provider, "Active", Color(0xFF047857))
                            val days = ChronoUnit.DAYS.between(today, coverageStatus.expiry).coerceAtLeast(0)
                            Text(
                                "Status: Active ($days Days Left • Expires ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))})",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Expires: ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        CoverageStatus.Returned -> {
                            CoverageHeader("Item Returned", "Completed", Color(0xFF047857))
                            Text("This item has been marked as returned. Coverage tracking is no longer active.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        CoverageStatus.Expired -> {
                            CoverageHeader("Coverage Expired", "Ended", Color.Gray)
                            Text("All known warranty and return windows for this item have concluded.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    if (!displayItem.statutoryRightsSummary.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "⚖️ Statutory Legal Rights",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = displayItem.statutoryRightsSummary,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 16.sp
                        )
                    }

                    if (!displayItem.returnPolicySourceUrl.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = { onOpenSupportUrl(displayItem.returnPolicySourceUrl) },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("View Official Merchant Policy Source", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    // On-demand AI Warranty Lookup
                    if (!item.hasWarranty || item.coverageLayers.none { it.type == CoverageType.MANUFACTURER_LIMITED }) {
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = { if (!isSearching) onLookupWarranty?.invoke() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            enabled = !isSearching
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Searching Official Data...", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            } else {
                                Text("🔎 Missing Warranty Info? Search Official Coverage", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (calculatedLayers.size > 1) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        Text("OTHER COVERAGE LAYERS", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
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
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val subtitle = when (layer.type) {
                                            CoverageType.CREDIT_CARD_EXTENDED -> "Activates ${layer.startDate.format(DateTimeFormatter.ofPattern("MMM yyyy"))}"
                                            CoverageType.MANUFACTURER_LIMITED -> "Active until ${layer.expiryDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                                            CoverageType.STORE_PROTECTION_PLAN -> "Active until ${layer.expiryDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                                            CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> "Covers early damage & theft"
                                            CoverageType.RETAILER_RETURN -> if (today.isAfter(layer.expiryDate)) "Return window ended" else "Store return active"
                                        }
                                        if (subtitle.isNotEmpty()) {
                                            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text(
                                        text = status,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (status == "[ Queued ]") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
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
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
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
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.CreditCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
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
                                Text("Paid with $cardBrand Credit Card?", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text("Add +1 Year Extended Warranty", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Switch(
                            checked = hasCardCoverage,
                            onCheckedChange = { checked ->
                                onToggleCreditCardCoverage?.invoke(checked)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
            }

            // 3. What You Need for the Claim
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("What You Need to File", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)

                    Column {
                        Text("1. Device Serial Number", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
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
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                            )
                        )
                    }

                    Column {
                        Text("2. Proof of Purchase", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = onExportReceipt,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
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
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("How to File a Claim", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)

                        currentSteps.forEachIndexed { index, step ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("${index + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Text(step, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, lineHeight = 18.sp, modifier = Modifier.weight(1f))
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
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Official Support Channels", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)

                        if (!portalUrl.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { onOpenSupportUrl(portalUrl) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open Official Support Portal", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (!phone.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { onCallPhone(phone) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                            ) {
                                Icon(Icons.Default.Phone, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (phone.contains("(")) "Call $phone" else "Call Support ($phone)",
                                    color = MaterialTheme.colorScheme.onSurface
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
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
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

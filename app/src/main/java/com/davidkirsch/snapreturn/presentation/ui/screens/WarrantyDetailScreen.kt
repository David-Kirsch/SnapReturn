package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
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
    cardBenefitRepository: com.davidkirsch.snapreturn.data.repository.CardBenefitRepository,
    onExportReceipt: () -> Unit,
    onOpenSupportUrl: (String) -> Unit,
    onCallPhone: (String) -> Unit,
    onUpdateSerialNumber: (String) -> Unit,
    onSetCreditCardTier: ((String?) -> Unit)? = null,
    onSetPrimaryCoverage: ((CoverageType?) -> Unit)? = null,
    onLookupWarranty: (() -> Unit)? = null,
    isSearching: Boolean = false
) {
    val today = LocalDate.now()
    
    val detectedNetwork = remember(item.paymentMethod) {
        cardBenefitRepository.detectNetwork(item.paymentMethod)
    }

    val isEligibleCategory = remember(item.category) {
        item.category.lowercase() in listOf("electronics", "home", "jewelry", "accessories")
    }

    val showCreditCardOptIn = detectedNetwork != null && isEligibleCategory

    // Coverage layers are now built from real, curated per-network/tier terms
    // (CardBenefitRepository) at the point the user opts in, not fabricated
    // here -- so displayItem is just item, kept as a name for the rest of
    // this file's existing references.
    val displayItem = item

    val calculatedLayers = remember(displayItem) { displayItem.getCalculatedCoverageLayers() }
    val coverageStatus = remember(displayItem, today) { displayItem.determineActiveCoverage(today) }

    val primaryLayer = when (coverageStatus) {
        is CoverageStatus.StoreReturnWindowActive -> calculatedLayers.find { it.type == CoverageType.RETAILER_RETURN }
        is CoverageStatus.PrimaryStorePlanActive -> calculatedLayers.find { it.type == CoverageType.STORE_PROTECTION_PLAN }
        is CoverageStatus.ManufacturerWarrantyActive -> calculatedLayers.find { it.type == CoverageType.MANUFACTURER_LIMITED }
        is CoverageStatus.CreditCardExtendedActive -> calculatedLayers.find { it.type == CoverageType.CREDIT_CARD_EXTENDED }
        is CoverageStatus.CreditCardPurchaseProtectionActive -> calculatedLayers.find { it.type == CoverageType.CREDIT_CARD_PURCHASE_PROTECTION }
        else -> calculatedLayers.find { it.type == CoverageType.RETAILER_RETURN }
    }

    // True when the user has manually picked which currently-overlapping
    // layer to treat as primary (see CoverageLayerRow's "Use this to file
    // instead" action below), rather than letting the default priority
    // order decide.
    val hasManualPrimaryOverride = item.preferredPrimaryCoverageType != null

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🛡️ ACTIVE PRIMARY COVERAGE", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp)
                        if (hasManualPrimaryOverride) {
                            TextButton(
                                onClick = { onSetPrimaryCoverage?.invoke(null) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 1.dp)
                            ) {
                                Text("Reset to Automatic", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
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
                            val storeCovered = (layer?.coveredSummary?.trim().takeIf { !it.isNullOrEmpty() } ?: "Drops, spills, battery, and hardware failure")
                            val storeExcluded = layer?.exclusionsSummary?.trim().orEmpty()
                            Text("✓ Covers: $storeCovered", fontSize = 12.sp, color = Color(0xFF047857), fontWeight = FontWeight.Medium)
                            if (storeExcluded.isNotEmpty()) {
                                Text("✕ Excludes: $storeExcluded", fontSize = 12.sp, color = Color(0xFFB91C1C))
                            }
                            Spacer(modifier = Modifier.height(4.dp))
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
                        is CoverageStatus.CreditCardPurchaseProtectionActive -> {
                            CoverageHeader(coverageStatus.provider, "Active", Color(0xFF047857))
                            Text(
                                "Your credit card's purchase protection is active on this item -- it covers theft or accidental damage on a recent purchase, separate from any manufacturer or store warranty.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val ccpCovered = primaryLayer?.coveredSummary?.trim().takeIf { !it.isNullOrEmpty() }
                            val ccpExcluded = primaryLayer?.exclusionsSummary?.trim().takeIf { !it.isNullOrEmpty() }
                            if (ccpCovered != null) {
                                Text("✓ Covers: $ccpCovered", fontSize = 12.sp, color = Color(0xFF047857), fontWeight = FontWeight.Medium)
                            }
                            if (ccpExcluded != null) {
                                Text("✕ Excludes: $ccpExcluded", fontSize = 12.sp, color = Color(0xFFB91C1C))
                            }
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

                        // Only the non-primary layers actually render as rows here, so
                        // the divider needs to go strictly between rendered rows -- not
                        // before the first or after the last -- which means filtering down
                        // to that list up front rather than deciding inside a plain forEach.
                        val otherLayers = calculatedLayers.filter { layer ->
                            val isPrimary = when (coverageStatus) {
                                is CoverageStatus.PrimaryStorePlanActive -> layer.type == CoverageType.STORE_PROTECTION_PLAN
                                is CoverageStatus.ManufacturerWarrantyActive -> layer.type == CoverageType.MANUFACTURER_LIMITED
                                is CoverageStatus.CreditCardExtendedActive -> layer.type == CoverageType.CREDIT_CARD_EXTENDED
                                is CoverageStatus.CreditCardPurchaseProtectionActive -> layer.type == CoverageType.CREDIT_CARD_PURCHASE_PROTECTION
                                is CoverageStatus.StoreReturnWindowActive -> layer.type == CoverageType.RETAILER_RETURN
                                else -> false
                            }
                            !isPrimary
                        }

                        otherLayers.forEachIndexed { index, layer ->
                            val (statusLabel, statusColor) = when {
                                today.isBefore(layer.startDate) -> "Starts Later" to MaterialTheme.colorScheme.primary
                                today.isAfter(layer.expiryDate) -> "Expired" to MaterialTheme.colorScheme.onSurfaceVariant
                                else -> "Also Active" to Color(0xFF047857)
                            }
                            // Only a layer that's genuinely active right now, alongside
                            // the current primary, is eligible to become the new primary --
                            // filing through something Queued (hasn't started) or Expired
                            // (no longer in effect) wouldn't make sense.
                            val canSetPrimary = statusLabel == "Also Active"

                            val yearLabel = if (layer.durationMonths >= 12) "${layer.durationMonths / 12}-Yr " else ""
                            // Extended warranty and purchase protection from the same card
                            // share one providerName (e.g. "Visa Signature") since they're
                            // the same underlying program -- add a suffix so the two don't
                            // render as identical-looking rows when both show up here at once.
                            val typeSuffix = when (layer.type) {
                                CoverageType.CREDIT_CARD_EXTENDED -> " Extended Warranty"
                                CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> " Purchase Protection"
                                else -> ""
                            }
                            val subtitle = when (layer.type) {
                                CoverageType.CREDIT_CARD_EXTENDED -> "Activates ${layer.startDate.format(DateTimeFormatter.ofPattern("MMM yyyy"))}"
                                CoverageType.MANUFACTURER_LIMITED -> "Active until ${layer.expiryDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                                CoverageType.STORE_PROTECTION_PLAN -> "Active until ${layer.expiryDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                                CoverageType.CREDIT_CARD_PURCHASE_PROTECTION -> "Covers early damage & theft · Active until ${layer.expiryDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                                CoverageType.RETAILER_RETURN -> if (today.isAfter(layer.expiryDate)) "Return window ended" else "Store return active"
                            }

                            CoverageLayerRow(
                                title = "$yearLabel${layer.providerName}$typeSuffix",
                                subtitle = subtitle,
                                statusLabel = statusLabel,
                                statusColor = statusColor,
                                coveredSummary = layer.coveredSummary,
                                exclusionsSummary = layer.exclusionsSummary,
                                canSetPrimary = canSetPrimary,
                                onSetPrimary = { onSetPrimaryCoverage?.invoke(layer.type) }
                            )

                            if (index < otherLayers.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(bottom = 10.dp),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Credit Card Coverage: real, curated per-network/tier terms
            if (showCreditCardOptIn && detectedNetwork != null) {
                val networkInfo = remember(detectedNetwork) { cardBenefitRepository.getNetwork(detectedNetwork) }
                // Includes both the network's generic tiers (Visa Signature, ...)
                // and any bank-specific programs that ride this network and
                // publish their own terms (e.g. Chase Sapphire's extended
                // warranty, which differs from plain Visa Signature).
                val programs = remember(detectedNetwork) { cardBenefitRepository.getSelectablePrograms(detectedNetwork) }
                val networkTiers = remember(detectedNetwork) { cardBenefitRepository.getTiers(detectedNetwork) }
                val currentLayerProviderName = remember(item) {
                    item.coverageLayers.firstOrNull {
                        it.type == CoverageType.CREDIT_CARD_EXTENDED || it.type == CoverageType.CREDIT_CARD_PURCHASE_PROTECTION
                    }?.providerName
                }
                val selectedProgram = remember(currentLayerProviderName, programs) {
                    programs.firstOrNull { it.displayName == currentLayerProviderName }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                Text("Paid with ${networkInfo?.displayName ?: detectedNetwork}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text("Real terms from the card network, not a guess", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        if (programs.isEmpty()) {
                            Text(
                                text = networkTiers.firstOrNull()?.notes
                                    ?: "${networkInfo?.displayName ?: detectedNetwork} doesn't offer extended warranty or purchase protection on any current card.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (programs.size == 1) {
                            val onlyProgram = programs.first()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("I have a card with these benefits", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                Switch(
                                    checked = selectedProgram != null,
                                    onCheckedChange = { checked ->
                                        onSetCreditCardTier?.invoke(if (checked) onlyProgram.key else null)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        } else {
                            // Issuer-specific programs (e.g. "Chase Sapphire Preferred /
                            // Sapphire Reserve") are listed ahead of the generic network
                            // tiers -- pick whichever actually matches your card.
                            Text("Which card is this?", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                programs.forEach { p ->
                                    FilterChip(
                                        selected = selectedProgram?.key == p.key,
                                        onClick = {
                                            onSetCreditCardTier?.invoke(if (selectedProgram?.key == p.key) null else p.key)
                                        },
                                        label = { Text(p.displayName, fontSize = 12.sp) }
                                    )
                                }
                            }
                            Text(
                                "Not sure? Pick the option closest to your card's name, or check its Guide to Benefits.",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (selectedProgram != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f)
                            ) {
                                Text(
                                    text = "As of ${cardBenefitRepository.asOf ?: "recently"}. " +
                                        (selectedProgram.benefits.notes ?: "Verify exact terms with the number on your card."),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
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

/**
 * One row in "Other Coverage Layers": a title/subtitle/status pill, with
 * what the layer actually covers and excludes collapsed behind a tap on
 * the info icon (rather than always shown) -- there so a user comparing
 * two simultaneously-active layers (e.g. a store plan vs. a card benefit)
 * can see which one actually applies to their situation, without turning
 * every row into a wall of green/red text by default.
 */
@Composable
private fun CoverageLayerRow(
    title: String,
    subtitle: String,
    statusLabel: String,
    statusColor: Color,
    coveredSummary: String?,
    exclusionsSummary: String?,
    canSetPrimary: Boolean = false,
    onSetPrimary: (() -> Unit)? = null
) {
    val hasDetails = !coveredSummary.isNullOrBlank() || !exclusionsSummary.isNullOrBlank()
    // The row is expandable if there's either covered/excluded info to show,
    // or a "use this to file instead" action to offer -- a layer that's
    // eligible to become primary but happens to have no covered/excluded
    // text should still be reachable.
    val canExpand = hasDetails || canSetPrimary
    var expanded by remember(title, subtitle) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (subtitle.isNotEmpty() && canExpand) {
                    // The info icon is embedded as inline content at the literal
                    // end of the subtitle string (not just placed after a Text in
                    // a Row) so it lands at the true end of the text even when
                    // the subtitle wraps onto a second line.
                    val infoIconId = "infoIcon"
                    val annotatedSubtitle = buildAnnotatedString {
                        append(subtitle)
                        append("  ")
                        appendInlineContent(infoIconId, "[info]")
                    }
                    Text(
                        text = annotatedSubtitle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        inlineContent = mapOf(
                            infoIconId to InlineTextContent(
                                Placeholder(
                                    width = 13.sp,
                                    height = 13.sp,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = if (expanded) "Hide what this covers" else "Show what this covers",
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = if (expanded) 0.9f else 0.55f),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        ),
                        modifier = Modifier.clickable(
                            onClickLabel = if (expanded) "Hide what this covers" else "Show what this covers"
                        ) { expanded = !expanded }
                    )
                } else if (subtitle.isNotEmpty()) {
                    Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (canExpand) {
                    // No subtitle text to anchor to -- fall back to a standalone
                    // tappable icon so the expand affordance still exists.
                    IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(24.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = if (expanded) "Hide what this covers" else "Show what this covers",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = if (expanded) 0.9f else 0.55f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = statusColor.copy(alpha = 0.12f)
            ) {
                Text(
                    text = statusLabel,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
            }
        }

        if (expanded && canExpand) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!coveredSummary.isNullOrBlank()) {
                    Row {
                        Text("✓ ", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF047857))
                        Text(coveredSummary, fontSize = 11.sp, color = Color(0xFF047857), lineHeight = 15.sp)
                    }
                }
                if (!exclusionsSummary.isNullOrBlank()) {
                    Row {
                        Text("✕ ", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB91C1C))
                        Text(exclusionsSummary, fontSize = 11.sp, color = Color(0xFFB91C1C), lineHeight = 15.sp)
                    }
                }
                // Only offered for a layer that's genuinely active right now
                // alongside the current primary -- see canSetPrimary at the
                // call site, computed from the "Also Active" status.
                if (canSetPrimary && onSetPrimary != null) {
                    FilledTonalButton(
                        onClick = onSetPrimary,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 1.dp)
                    ) {
                        Text("Use This to File Instead", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

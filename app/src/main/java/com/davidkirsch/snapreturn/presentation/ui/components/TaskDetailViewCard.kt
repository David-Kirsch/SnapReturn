package com.davidkirsch.snapreturn.presentation.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.davidkirsch.snapreturn.domain.model.*
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import com.davidkirsch.snapreturn.ui.theme.LightCanvas
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Composable
fun TaskDetailViewCard(
    task: ReceiptItem,
    priceDropInfo: PriceDropInfo? = null,
    subscriptionTier: SubscriptionTier = SubscriptionTier.FREE,
    onMarkAsReturned: (ReceiptItem) -> Unit = {},
    onRevertReturn: (ReceiptItem) -> Unit = {},
    onViewWarranty: (ReceiptItem) -> Unit = {},
    onResetMatch: (ReceiptItem) -> Unit = {},
    barcodeManager: BarcodeManager
) {
    val today = LocalDate.now()
    val context = LocalContext.current
    val coverageStatus = task.determineActiveCoverage(today)
    val barcodeBitmap = remember(task.barcodeValue, task.barcodeFormat) {
        task.barcodeValue?.let { value ->
            barcodeManager.generateCleanBarcode(value, task.barcodeFormat)
        }
    }

    var showFullImage by remember { mutableStateOf(false) }
    var showFullStockImage by remember { mutableStateOf(false) }
    var showFullBarcode by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // 0. Hero Image
// ... (existing code)
        if (task.stockImageUrl.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clickable { showFullStockImage = true }
            ) {
                AsyncImage(
                    model = task.stockImageUrl,
                    contentDescription = task.itemName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
        }

        // PRICE DROP BANNER
        // Show if we have a transient price drop alert OR if the item has a persisted lower price
        val isProTier = subscriptionTier == SubscriptionTier.PRO
        val activePriceDrop = if (isProTier) {
            priceDropInfo ?: if (task.lastAlertedPrice != null && task.lastAlertedPrice < task.unitPrice) {
                PriceDropInfo(
                    receiptId = task.receiptId,
                    itemId = task.id,
                    cheaperPrice = task.lastAlertedPrice,
                    merchantName = task.lastAlertedMerchant ?: "Another Retailer",
                    shoppingUrl = task.lastAlertedUrl ?: "",
                    listingsJson = task.lastAlertedListingsJson
                )
            } else null
        } else null

        // Only show price drops if the item is not returned and return window is active
        val today = LocalDate.now()
        val isReturnWindowActive = !task.isReturned && !today.isAfter(task.returnDeadlineDate)

        if (activePriceDrop != null && isReturnWindowActive) {
            PriceDropBanner(
                priceDropInfo = activePriceDrop,
                marketListings = task.marketListings,
                onViewDeal = { url ->
                    if (url.isNotEmpty()) {
                        try {
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            android.util.Log.e("TaskDetailView", "Failed to open deal URL", e)
                        }
                    }
                },
                onResetMatch = { onResetMatch(task) }
            )
        }

        // 1. Item Header Summary
        Surface(
            shape = RoundedCornerShape(20.dp),
// ... (rest of the file)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (task.merchantFaviconUrl != null) {
                                AsyncImage(
                                    model = task.merchantFaviconUrl,
                                    contentDescription = task.merchantName,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = task.merchantName,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = task.itemName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row {
                            Text(
                                text = "Purchased ${
                                    task.purchaseDate.format(
                                        DateTimeFormatter.ofPattern("MMM dd, yyyy")
                                    )
                                }",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "$${String.format(java.util.Locale.US, "%.2f", task.totalPrice)}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 2. SMART COVERAGE ADVISOR (Compact Version)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                val (statusText, statusColor) = when {
                    task.isReturned -> "Complete" to Color(0xFF047857)
                    coverageStatus is CoverageStatus.StoreReturnWindowActive -> {
                        val days = ChronoUnit.DAYS.between(today, coverageStatus.expiry)
                        (if (days <= 3) "Expiring Soon" else "Active") to (if (days <= 3) Color(0xFFE11D48) else Color(0xFF047857))
                    }
                    coverageStatus is CoverageStatus.PrimaryStorePlanActive -> "Active" to Color(0xFF047857)
                    coverageStatus is CoverageStatus.ManufacturerWarrantyActive -> "Active" to Color(0xFF047857)
                    coverageStatus is CoverageStatus.CreditCardExtendedActive -> "Active" to Color(0xFF047857)
                    else -> "Expired" to Color.Gray
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🛡️ ACTIVE PROTECTION", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
                    Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.1f)) {
                        Text(
                            text = statusText.uppercase(),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = statusColor
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))

                if (task.isReturned) {
                    CoverageRow(
                        title = "Item Returned",
                        color = statusColor,
                        subtitle = "Returned on ${task.returnedAt?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM dd, yyyy")) } ?: "Unknown"}"
                    )
                } else {
                    when (coverageStatus) {
                        is CoverageStatus.StoreReturnWindowActive -> {
                            val days = ChronoUnit.DAYS.between(today, coverageStatus.expiry)
                            CoverageRow(
                                title = "Retailer Return Window",
                                color = statusColor,
                                subtitle = "Return by ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))} ($days days left)"
                            )
                        }
                        is CoverageStatus.PrimaryStorePlanActive -> {
                            CoverageRow(
                                title = coverageStatus.provider,
                                color = statusColor,
                                subtitle = "Protection plan expires ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM yyyy"))}"
                            )
                        }
                        is CoverageStatus.ManufacturerWarrantyActive -> {
                            CoverageRow(
                                title = "Manufacturer Warranty",
                                color = statusColor,
                                subtitle = "OEM coverage until ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                            )
                        }
                        is CoverageStatus.CreditCardExtendedActive -> {
                            CoverageRow(
                                title = coverageStatus.provider,
                                color = statusColor,
                                subtitle = "Card extension active until ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                            )
                        }
                        CoverageStatus.Expired -> {
                            CoverageRow(
                                title = "Coverage Ended",
                                color = statusColor,
                                subtitle = "All standard return and warranty windows have passed"
                            )
                        }
                        CoverageStatus.Returned -> {
                            // This branch is technically redundant due to the if (task.isReturned) check above,
                            // but required for exhaustiveness.
                            CoverageRow(
                                title = "Item Returned",
                                color = statusColor,
                                subtitle = "Returned on ${task.returnedAt?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM dd, yyyy")) } ?: "Unknown"}"
                            )
                        }
                    }
                }
                
                if (task.hasWarranty) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { onViewWarranty(task) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f), contentColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp),
                        elevation = null
                    ) {
                        Text("Open Warranty Passport", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        // 3. Item Metadata & Notes
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    DetailItem("Category", task.category, Modifier.weight(1f))
                    if (!task.serialNumber.isNullOrBlank()) {
                        DetailItem("Serial Number", task.serialNumber, Modifier.weight(1f))
                    }
                }
                
                Column {
                    Text("Notes / Instructions", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = task.notes ?: "No additional notes for this item.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )
                }
            }
        }

        // 4. Evidence (Receipt & Barcode)
        if (task.imageUri != null || barcodeBitmap != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("PROOF OF PURCHASE", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        task.imageUri?.let { uri ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(100.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.background)
                                    .clickable { showFullImage = true }
                            ) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Receipt",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                Surface(
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color.Black.copy(alpha = 0.6f)
                                ) {
                                    Text("Receipt", color = Color.White, fontSize = 9.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                }
                            }
                        }

                        barcodeBitmap?.let { bitmap ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(100.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                                    .clickable { showFullBarcode = true }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                androidx.compose.foundation.Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Barcode",
                                    modifier = Modifier.fillMaxWidth().height(40.dp),
                                    contentScale = ContentScale.FillBounds,
                                    filterQuality = FilterQuality.None
                                )
                                Text(task.barcodeValue ?: "", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // 5. Primary Action
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            if (!task.isReturned) {
                Button(
                    onClick = { onMarkAsReturned(task) },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Check, null)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Mark as Returned", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(
                    onClick = { onRevertReturn(task) },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                ) {
                    Icon(Icons.Default.History, null, tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Revert to Active", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(100.dp))
    }

    // Full Image Viewer Dialog (Receipt)
    if (showFullImage && task.imageUri != null) {
        Dialog(
            onDismissRequest = { showFullImage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) {
                ZoomableImage(model = task.imageUri, contentDescription = "Full Receipt", modifier = Modifier.fillMaxSize().padding(16.dp))
                IconButton(onClick = { showFullImage = false }, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    Icon(Icons.Default.Close, "Close", tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }

    // Full Stock Image Viewer Dialog
    if (showFullStockImage && task.stockImageUrl.isNotEmpty()) {
        Dialog(
            onDismissRequest = { showFullStockImage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) {
                ZoomableImage(model = task.stockImageUrl, contentDescription = "Item Image", modifier = Modifier.fillMaxSize().padding(16.dp))
                IconButton(onClick = { showFullStockImage = false }, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    Icon(Icons.Default.Close, "Close", tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }

    // Full Barcode Viewer Dialog
    if (showFullBarcode && barcodeBitmap != null && task.barcodeValue != null) {
        BarcodeViewerDialog(barcodeBitmap = barcodeBitmap, barcodeValue = task.barcodeValue, onDismiss = { showFullBarcode = false })
    }
}

@Composable
private fun CoverageRow(title: String, color: Color, subtitle: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(shape = CircleShape, color = color.copy(alpha = 0.1f), modifier = Modifier.size(40.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(if (color == Color.Gray) Icons.Default.Info else Icons.Default.Check, null, tint = color, modifier = Modifier.size(20.dp))
            }
        }
        Column {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DetailItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun PriceDropBanner(
    priceDropInfo: PriceDropInfo,
    marketListings: List<PriceDropListing> = emptyList(),
    onViewDeal: (String) -> Unit,
    onResetMatch: (() -> Unit)? = null
) {
    val listings = remember(priceDropInfo.listingsJson, marketListings) {
        val parsedFromInfo = PriceDropListing.parseListingsJson(priceDropInfo.listingsJson)
        if (parsedFromInfo.isNotEmpty()) {
            parsedFromInfo
        } else if (marketListings.any { it.seller.isNotEmpty() || it.price > 0 }) {
            marketListings
        } else {
            listOf(PriceDropListing(priceDropInfo.cheaperPrice, priceDropInfo.merchantName, priceDropInfo.shoppingUrl))
        }
    }.take(3)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF0D9488).copy(alpha = 0.1f),
            contentColor = Color(0xFF0D9488)
        ),
        border = BorderStroke(1.dp, Color(0xFF0D9488).copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF0D9488).copy(alpha = 0.2f),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("💰", fontSize = 16.sp)
                    }
                }

                Text(
                    text = if (listings.size > 1) "Top Price Drops Found" else "Price Drop Alert!",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }

            listings.forEachIndexed { index, listing ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$${
                                    String.format(
                                        java.util.Locale.US,
                                        "%.2f",
                                        listing.price
                                    )
                                }",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = listing.seller,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Button(
                        onClick = { onViewDeal(listing.shopping_url) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0D9488),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("View", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                
                if (index < listings.size - 1) {
                    HorizontalDivider(color = Color(0xFF0D9488).copy(alpha = 0.1f))
                }
            }

            if (onResetMatch != null) {
                HorizontalDivider(color = Color(0xFF0D9488).copy(alpha = 0.15f))
                TextButton(
                    onClick = onResetMatch,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(vertical = 0.dp, horizontal = 8.dp)
                ) {
                    Text(
                        text = "Incorrect item? Reset match",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

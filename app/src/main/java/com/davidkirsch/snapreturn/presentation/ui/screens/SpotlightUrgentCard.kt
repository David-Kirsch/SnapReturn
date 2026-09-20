package com.davidkirsch.snapreturn.presentation.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.presentation.ui.components.*
import com.davidkirsch.snapreturn.presentation.ui.utils.MerchantUtils
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.HomeViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SettingsViewModel
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import com.davidkirsch.snapreturn.presentation.utils.horizontalFadingEdges
import com.davidkirsch.snapreturn.presentation.utils.horizontalScrollbar
import com.davidkirsch.snapreturn.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@Composable
fun UrgentReturnHeader(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                color = Color(0xFFE11D48).copy(alpha = 0.12f),
                shape = CircleShape,
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("⚡", fontSize = 12.sp)
                }
            }
            Text(
                text = "Last Chance Returns",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun SpotlightUrgentCard(
    task: ReceiptItem,
    currentDate: LocalDate,
    remindersDaysBefore: Int,
    isLocked: Boolean,
    subscriptionTier: com.davidkirsch.snapreturn.domain.model.SubscriptionTier,
    barcodeManager: BarcodeManager,
    onViewDetails: () -> Unit,
    onMarkReturned: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val daysUntil = task.returnDeadlineDate?.let { ChronoUnit.DAYS.between(currentDate, it).toInt() }
    val formatter = java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy")
    val deadlineStr = task.returnDeadlineDate?.format(formatter) ?: "Unknown"

    val imageUrlToLoad = remember(task.stockImageUrl, task.merchantFaviconUrl) {
        if (!task.stockImageUrl.isNullOrBlank()) task.stockImageUrl
        else if (!task.merchantFaviconUrl.isNullOrBlank()) task.merchantFaviconUrl
        else null
    }

    val merchantLogo = remember(task.merchantName) {
        MerchantUtils.getMerchantLogo(context, task.merchantName)
    }

    val categoryIcon = remember(task.category) {
        when (task.category.lowercase()) {
            "clothing" -> Icons.Default.Checkroom
            "electronics" -> Icons.Default.Devices
            "jewelry" -> Icons.Default.Diamond
            "accessories" -> Icons.Default.Watch
            "home" -> Icons.Default.Home
            "groceries" -> Icons.Default.LocalGroceryStore
            else -> Icons.Default.ShoppingCart
        }
    }

    val barcodeBitmap = remember(task.barcodeValue, task.barcodeFormat) {
        task.barcodeValue?.takeIf { it.isNotBlank() }?.let { value ->
            barcodeManager.generateCleanBarcode(value, task.barcodeFormat)
        }
    }

    val hasBarcode = !task.barcodeValue.isNullOrBlank() && barcodeBitmap != null
    val hasReceipt = !task.imageUri.isNullOrBlank()

    var showFullBarcodeDialog by remember { mutableStateOf(false) }
    var showFullReceiptDialog by remember { mutableStateOf(false) }

    val imgColorFilter = remember(isLocked) {
        if (isLocked) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }

    val primaryButtonText = if (isLocked) {
        if (hasBarcode) "Unlock Barcode" else if (hasReceipt) "Unlock Receipt" else "Unlock Details"
    } else {
        if (hasBarcode) "View Barcode" else if (hasReceipt) "View Receipt" else "View Details"
    }

    val primaryButtonIcon = if (isLocked) {
        Icons.Default.Lock
    } else {
        if (hasBarcode) Icons.Default.Receipt else if (hasReceipt) Icons.AutoMirrored.Filled.ReceiptLong else Icons.Default.Info
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isLocked) {
                if (isSystemInDarkTheme()) Color.DarkGray.copy(alpha = 0.2f) else Color(0xFFF3F4F6)
            } else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
            else Color(0xFFF43F5E).copy(alpha = 0.35f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isLocked) 0.dp else 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onViewDetails() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isLocked) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier
                        .size(96.dp)
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp)
                        .rotate(-15f)
                        .alpha(0.08f),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .alpha(if (isLocked) 0.6f else 1.0f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        else Color(0xFFE11D48).copy(alpha = 0.12f),
                        border = BorderStroke(
                            1.dp,
                            if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                            else Color(0xFFE11D48).copy(alpha = 0.25f)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (isLocked) "🔒 ITEM LOCKED" else if (daysUntil == 0) "﹗DUE TODAY" else "RETURN WITHIN $daysUntil DAYS ($deadlineStr)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isLocked) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFE11D48),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!imageUrlToLoad.isNullOrBlank()) {
                                AsyncImage(
                                    model = imageUrlToLoad,
                                    contentDescription = task.itemName,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Fit,
                                    colorFilter = imgColorFilter
                                )
                            } else if (!task.merchantFaviconUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = task.merchantFaviconUrl,
                                    contentDescription = task.merchantName,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Fit,
                                    colorFilter = imgColorFilter
                                )
                            } else if (merchantLogo != null) {
                                Image(
                                    painter = painterResource(id = merchantLogo),
                                    contentDescription = task.merchantName,
                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                    contentScale = ContentScale.Fit,
                                    colorFilter = imgColorFilter
                                )
                            } else {
                                Icon(
                                    imageVector = categoryIcon,
                                    contentDescription = task.category,
                                    tint = if (isLocked) Color.Gray else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.itemName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isLocked) Color.Gray else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = task.merchantName,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = CurrencyFormatter.format(task.totalPrice, task.currency),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isLocked) Color.Gray else MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (isLocked) {
                                onViewDetails()
                            } else {
                                if (hasBarcode) {
                                    showFullBarcodeDialog = true
                                } else if (hasReceipt) {
                                    showFullReceiptDialog = true
                                } else {
                                    onViewDetails()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLocked) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
                            contentColor = if (isLocked) MaterialTheme.colorScheme.onSurfaceVariant else if (isSystemInDarkTheme()) Color.Black else Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Icon(
                            imageVector = primaryButtonIcon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = primaryButtonText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onMarkReturned,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isLocked) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primary
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Mark Returned",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    // Full Barcode Viewer Dialog
    if (showFullBarcodeDialog && barcodeBitmap != null && task.barcodeValue != null) {
        BarcodeViewerDialog(
            barcodeBitmap = barcodeBitmap,
            barcodeValue = task.barcodeValue,
            onDismiss = { showFullBarcodeDialog = false }
        )
    }

    // Full Receipt Image Dialog
    if (showFullReceiptDialog && !task.imageUri.isNullOrBlank()) {
        Dialog(
            onDismissRequest = { showFullReceiptDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                ZoomableImage(
                    model = task.imageUri,
                    contentDescription = "Full Receipt",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                IconButton(
                    onClick = { showFullReceiptDialog = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}

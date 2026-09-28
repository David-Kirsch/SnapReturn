package com.davidkirsch.snapreturn.presentation.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import com.davidkirsch.snapreturn.presentation.ui.utils.MerchantUtils
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

@Composable
fun TaskListSection(
    tasks: List<ReceiptItem> = emptyList(),
    allTasks: List<ReceiptItem> = emptyList(),
    limit: Int? = null,
    unlockedSlotsCount: Int = 1,
    currentDate: LocalDate = LocalDate.now(),
    remindersDaysBefore: Int = 3,
    isSubscribed: Boolean = true,
    subscriptionTier: SubscriptionTier = SubscriptionTier.FREE,
    showSwipeHint: Boolean = false,
    hideExpiredReturnStatus: Boolean = false,
    onTaskClick: (ReceiptItem) -> Unit = {},
    onTaskEdit: (ReceiptItem) -> Unit = {},
    onTaskDelete: (ReceiptItem) -> Unit = {},
    onLockedTaskClick: () -> Unit = {}
) {
    val displayTasks = remember(tasks, limit) {
        if (limit != null) tasks.take(limit) else tasks
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        if (displayTasks.isEmpty()) {
            // ... (empty state)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No upcoming return deadlines.\nScan a receipt to get started!",
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                displayTasks.forEachIndexed { index, task ->
                    val isLocked = !isSubscribed && allTasks.indexOfFirst { it.id == task.id } >= unlockedSlotsCount
                    
                    SwipeableTaskItem(
                        key = task.id,
                        onEdit = { if (!isLocked) onTaskEdit(task) },
                        onDelete = { onTaskDelete(task) },
                        enabled = !isLocked,
                        triggerHint = showSwipeHint && index == 0
                    ) {
                        TaskListItem(
                            task = task.toUiModel(currentDate, remindersDaysBefore, isLocked = isLocked, subscriptionTier = subscriptionTier, hideExpiredReturnStatus = hideExpiredReturnStatus),
                            onTaskClick = { 
                                if (isLocked) onLockedTaskClick() 
                                else onTaskClick(task) 
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

fun ReceiptItem.toUiModel(
    currentDate: LocalDate, 
    remindersDaysBefore: Int = 3, 
    isLocked: Boolean = false,
    subscriptionTier: SubscriptionTier = SubscriptionTier.FREE,
    hideExpiredReturnStatus: Boolean = false
): TaskListItemData {
    val deadline = this.returnDeadlineDate
    val daysUntil = deadline?.let { ChronoUnit.DAYS.between(currentDate, it) }
    val status = when {
        this.isReturned -> "Returned"
        // A verified 0-day policy means the item was confirmed non-returnable
        // (opened software, recorded media, final sale, etc.) -- distinct
        // from an unknown or expired window.
        this.returnPolicyDays == 0 -> "No Returns Accepted"
        daysUntil == null -> "Return window unknown"
        daysUntil < 0 -> "Return window expired"
        daysUntil == 0L -> "Return by Today"
        daysUntil == 1L -> "Return by Tomorrow"
        else -> "Return within $daysUntil Days"
    }

    val deadlineFormatter = DateTimeFormatter.ofPattern("MMM dd")
    val dateStr = if (this.isReturned && this.returnedAt != null) {
        Instant.ofEpochMilli(this.returnedAt)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(deadlineFormatter)
    } else {
        deadline?.format(deadlineFormatter) ?: "Unknown"
    }

    val priceText = CurrencyFormatter.format(this.totalPrice, this.currency)

    val categoryIcon = when (this.category.lowercase()) {
        "clothing" -> Icons.Default.Checkroom
        "electronics" -> Icons.Default.Devices
        "jewelry" -> Icons.Default.Diamond
        "accessories" -> Icons.Default.Watch
        "home" -> Icons.Default.Home
        "groceries" -> Icons.Default.LocalGroceryStore
        else -> Icons.Default.ShoppingCart
    }

    var warrantyStatus: String? = null
    var warrantyDateStr: String? = null
    
    // Extract warranty specific info even if return window is currently primary
    if (!this.isReturned) {
        val layers = getCalculatedCoverageLayers()
        val activeWarranty = layers.find { 
            it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.RETAILER_RETURN &&
            !currentDate.isBefore(it.startDate) && !currentDate.isAfter(it.expiryDate) 
        }
        
        if (activeWarranty != null) {
            val daysUntilWarranty = ChronoUnit.DAYS.between(currentDate, activeWarranty.expiryDate)
            val label = when(activeWarranty.type) {
                com.davidkirsch.snapreturn.domain.model.CoverageType.STORE_PROTECTION_PLAN -> if (activeWarranty.providerName.contains("AppleCare", ignoreCase = true)) "AppleCare+" else "Protection Plan"
                com.davidkirsch.snapreturn.domain.model.CoverageType.CREDIT_CARD_EXTENDED -> "CC Extension"
                else -> "Warranty"
            }
            warrantyStatus = "Active $label ($daysUntilWarranty days left)"
            warrantyDateStr = activeWarranty.expiryDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))
        } else if (this.hasWarranty) {
            // Fallback for expired or not-yet-started warranties
            val latestExpiry = layers.filter { it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.RETAILER_RETURN }
                .map { it.expiryDate }.maxOrNull()
            
            if (latestExpiry != null && currentDate.isAfter(latestExpiry)) {
                warrantyStatus = "Expired Warranty"
                warrantyDateStr = latestExpiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))
            }
        }
    }

    val hideReturnStatus = hideExpiredReturnStatus && (daysUntil ?: 0) < 0

    return TaskListItemData(
        id = this.id,
        icon = if (this.isReturned) Icons.Default.CheckCircle else categoryIcon,
        title = this.itemName,
        status = status,
        amount = priceText,
        notificationCount = if ((daysUntil ?: Long.MAX_VALUE) <= 1 && !this.isReturned) 1 else 0,
        isOverdue = (daysUntil ?: Long.MAX_VALUE) <= remindersDaysBefore && !this.isReturned,
        merchantName = this.merchantName,
        deadlineDate = dateStr,
        hasWarranty = this.hasWarranty,
        warrantyStatus = warrantyStatus,
        warrantyDate = warrantyDateStr,
        isLocked = isLocked,
        stockImageUrl = this.stockImageUrl,
        lastAlertedPrice = this.lastAlertedPrice,
        lastAlertedMerchant = this.lastAlertedMerchant,
        unitPrice = this.unitPrice,
        isReturnWindowActive = !this.isReturned && (deadline != null && !currentDate.isAfter(deadline)),
        isProTier = subscriptionTier == SubscriptionTier.PRO || (this.priceTrackingActive && this.priceTrackingUntil != null && this.priceTrackingUntil > System.currentTimeMillis()),
        merchantFaviconUrl = this.merchantFaviconUrl,
        hideReturnStatus = hideReturnStatus
    )
}

data class TaskListItemData(
    val id: String,
    val icon: ImageVector,
    val title: String,
    val status: String,
    val amount: String,
    val notificationCount: Int,
    val isOverdue: Boolean = false,
    val merchantName: String? = null,
    val deadlineDate: String? = null,
    val hasWarranty: Boolean = false,
    val warrantyStatus: String? = null,
    val warrantyDate: String? = null,
    val isLocked: Boolean = false,
    val stockImageUrl: String? = null,
    val lastAlertedPrice: Double? = null,
    val lastAlertedMerchant: String? = null,
    val unitPrice: Double = 0.0,
    val isReturnWindowActive: Boolean = true,
    val isProTier: Boolean = false,
    val merchantFaviconUrl: String? = null,
    val hideReturnStatus: Boolean = false
)

val PLACEHOLDER_TASKS = listOf(
    TaskListItemData(
        id = "1",
        icon = Icons.Default.Favorite,
        title = "Office Supplies - Target",
        status = "Due Today",
        amount = "$124.50",
        notificationCount = 2
    ),
    TaskListItemData(
        id = "2",
        icon = Icons.Default.Build,
        title = "Tech Upgrade - Best Buy",
        status = "Due in 3 Days",
        amount = "$899.99",
        notificationCount = 0
    ),
    TaskListItemData(
        id = "3",
        icon = Icons.Default.Favorite,
        title = "Travel Expenses - Delta",
        status = "Overdue",
        amount = "$450.00",
        notificationCount = 0,
        isOverdue = true
    )
)

@Composable
fun SwipeableTaskItem(
    key: Any,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit,
    enabled: Boolean = true,
    triggerHint: Boolean = false,
    content: @Composable () -> Unit
) {
    var showDeleteConfirm by remember(key) { mutableStateOf(false) }
    val offsetX = remember(key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var componentSize by remember { mutableStateOf(IntSize.Zero) }
    
    // Thresholds: Swipe 50% of the item width to trigger
    val triggerThreshold = componentSize.width * 0.5f

    // Peek animation hint
    val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(triggerHint, componentSize) {
        if (triggerHint && componentSize.width > 0) {
            try {
                val peekDistance = with(density) { 300.dp.toPx() }
                kotlinx.coroutines.delay(800) // Wait for screen transition
                // Peek Right (Edit)
                offsetX.animateTo(peekDistance, tween(600))
                kotlinx.coroutines.delay(300)
                offsetX.animateTo(0f, tween(400))
                kotlinx.coroutines.delay(200)
                // Peek Left (Delete)
                offsetX.animateTo(-peekDistance, tween(600))
                kotlinx.coroutines.delay(300)
                offsetX.animateTo(0f, tween(400))
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    offsetX.snapTo(0f)
                }
            }
        }
    }
    
    if (showDeleteConfirm) {
        // ... (existing AlertDialog code)
        AlertDialog(
            onDismissRequest = { 
                showDeleteConfirm = false
                scope.launch {
                    offsetX.animateTo(0f, tween(250))
                }
            },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete Item", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = { Text("Are you sure you want to delete this item and its receipt? This action cannot be undone.", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            // First animate off screen for a smooth visual exit
                            offsetX.animateTo(
                                targetValue = -componentSize.width.toFloat() * 1.5f, 
                                animationSpec = tween(durationMillis = 300)
                            )
                            // Then trigger the actual data removal
                            onDelete()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { 
                    showDeleteConfirm = false
                    scope.launch {
                        offsetX.animateTo(0f, tween(250))
                    }
                }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { componentSize = it }
    ) {
        // Backgrounds based on swipe direction
        if (offsetX.value < 0) {
            // Red delete background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .matchParentSize()
                    .background(Color(0xFFE11D48), shape = RoundedCornerShape(20.dp))
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "swipe left to delete",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else if (offsetX.value > 0 && enabled) {
            // Teal edit background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(20.dp))
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit",
                        tint = if (isSystemInDarkTheme()) Color.Black else Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "swipe right to edit",
                        color = if (isSystemInDarkTheme()) Color.Black else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        
        // Swipeable content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(key, enabled) {
                    detectHorizontalDragGestures(
                        onDragCancel = {
                            scope.launch { offsetX.animateTo(0f) }
                        },
                        onDragEnd = {
                            scope.launch {
                                when {
                                    offsetX.value < -triggerThreshold -> {
                                        // Swipe Left -> Delete (Always allowed)
                                        showDeleteConfirm = true
                                        offsetX.animateTo(0f, tween(250))
                                    }
                                    offsetX.value > triggerThreshold && enabled -> {
                                        // Swipe Right -> Edit (Only if enabled)
                                        offsetX.animateTo(0f, tween(250))
                                        onEdit()
                                    }
                                    else -> {
                                        // Snap back if not swiped far enough
                                        offsetX.animateTo(0f, tween(250))
                                    }
                                }
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                // Resist swiping beyond the screen width
                                val newOffset = if (dragAmount > 0 && !enabled) {
                                    // Restrict right swipe if not enabled
                                    (offsetX.value + dragAmount).coerceAtMost(20f)
                                } else {
                                    offsetX.value + dragAmount
                                }
                                offsetX.snapTo(newOffset)
                            }
                        }
                    )
                }
        ) {
            content()
        }
    }
}

@Composable
fun TaskListItem(
    task: TaskListItemData,
    onTaskClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(20.dp)
    val isLocked = task.isLocked
    val context = LocalContext.current
    val merchantLogo = remember(task.merchantName) { MerchantUtils.getMerchantLogo(context, task.merchantName) }
    val imgColorFilter = remember(isLocked) {
        if (isLocked) androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }) else null
    }
    val showDeal = !isLocked && task.isProTier && task.lastAlertedPrice != null && task.lastAlertedPrice < task.unitPrice && task.isReturnWindowActive

    Surface(
        onClick = onTaskClick,
        shape = cardShape,
        color = if (isLocked) {
            if (isSystemInDarkTheme()) Color.DarkGray.copy(alpha = 0.2f) else Color(0xFFF3F4F6)
        } else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (showDeal) Color(0xFFFFC107).copy(alpha = 0.35f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        shadowElevation = if (isLocked) 0.dp else 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .alpha(if (isLocked) 0.6f else 1.0f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (task.merchantName != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (task.merchantFaviconUrl != null) {
                                Surface(
                                    modifier = Modifier.size(24.dp),
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.05f)
                                ) {
                                    AsyncImage(
                                        model = task.merchantFaviconUrl,
                                        contentDescription = task.merchantName,
                                        modifier = Modifier.fillMaxSize().padding(3.dp),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                        colorFilter = imgColorFilter
                                    )
                                }
                            } else if (merchantLogo != null) {
                                Image(
                                    painter = painterResource(id = merchantLogo),
                                    contentDescription = task.merchantName,
                                    modifier = Modifier
                                        .height(20.dp)
                                        .widthIn(max = 60.dp),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                    colorFilter = imgColorFilter
                                )
                            } else {
                                Surface(
                                    color = if (isLocked) Color.LightGray.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = task.merchantName,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isLocked) Color.Gray else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (task.merchantFaviconUrl != null || merchantLogo != null) {
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = task.merchantName,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLocked) Color.Gray else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Price Drop Indicator
                        if (showDeal) {
                            Surface(
                                color = Color(0xFF0D9488).copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color(0xFF0D9488).copy(alpha = 0.25f)),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AttachMoney,
                                        contentDescription = null,
                                        tint = Color(0xFF0D9488),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "PRICE DROP",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF0D9488)
                                    )
                                }
                            }
                        }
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
                            if (!task.stockImageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = task.stockImageUrl,
                                    contentDescription = task.title,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                    colorFilter = imgColorFilter
                                )
                            } else if (task.merchantFaviconUrl != null) {
                                AsyncImage(
                                    model = task.merchantFaviconUrl,
                                    contentDescription = task.merchantName,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                    colorFilter = imgColorFilter
                                )
                            } else if (merchantLogo != null) {
                                Image(
                                    painter = painterResource(id = merchantLogo),
                                    contentDescription = task.merchantName,
                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                    colorFilter = imgColorFilter
                                )
                            } else {
                                Icon(
                                    imageVector = task.icon,
                                    contentDescription = task.title,
                                    tint = if (isLocked) Color.Gray else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isLocked) Color.Gray else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = task.amount,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isLocked) Color.Gray else MaterialTheme.colorScheme.primary,
                                fontSize = 17.sp
                            )
                        }

                        if (!task.hideReturnStatus) {
                            val badgeBg = when {
                                isLocked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                task.status == "Returned" -> Color(0xFF00B259).copy(alpha = 0.12f)
                                task.isOverdue -> Color(0xFFE11D48).copy(alpha = 0.12f)
                                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            }
                            val badgeBorder = when {
                                isLocked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                task.status == "Returned" -> Color(0xFF00B259).copy(alpha = 0.25f)
                                task.isOverdue -> Color(0xFFE11D48).copy(alpha = 0.25f)
                                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            }
                            val badgeTextColor = when {
                                isLocked -> Color.Gray
                                task.status == "Returned" -> Color(0xFF00B259)
                                task.isOverdue -> Color(0xFFE11D48)
                                else -> MaterialTheme.colorScheme.primary
                            }
                            val badgeText = when {
                                isLocked -> "🔒 Item Locked"
                                task.status == "Returned" -> if (task.deadlineDate != null) "✓ Returned (${task.deadlineDate})" else "✓ Returned"
                                task.isOverdue -> if (task.deadlineDate != null) "${task.status} (${task.deadlineDate})" else "${task.status}"
                                else -> if (task.deadlineDate != null) "⏱️ ${task.status} (${task.deadlineDate})" else "⏱️ ${task.status}"
                            }

                            Surface(
                                color = badgeBg,
                                border = BorderStroke(1.dp, badgeBorder),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = badgeTextColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                if (task.hasWarranty && task.warrantyStatus != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            // Weighted + ellipsized so a long label ("Active Protection Plan
                            // (723 days left)") shrinks instead of squeezing the date on the
                            // right into too little width and wrapping it onto two lines --
                            // the date is the thing that always needs to stay intact.
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text("🛡️", fontSize = 11.sp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isLocked) "Premium required for warranty tracking" else task.warrantyStatus,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLocked) Color.Gray else MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            
                            if (!isLocked && task.warrantyDate != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "(${task.warrantyDate})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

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
        }
    }
}

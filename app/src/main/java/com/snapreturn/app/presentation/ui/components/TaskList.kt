package com.snapreturn.app.presentation.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapreturn.app.domain.model.ReceiptItem
import com.snapreturn.app.ui.theme.TaskTileBackground
import com.snapreturn.app.ui.theme.TextDark
import com.snapreturn.app.ui.theme.TextMuted
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

@Composable
fun TaskListSection(
    tasks: List<ReceiptItem> = emptyList(),
    limit: Int? = null,
    currentDate: LocalDate = LocalDate.now(),
    remindersDaysBefore: Int = 3,
    onTaskClick: (ReceiptItem) -> Unit = {},
    onTaskEdit: (ReceiptItem) -> Unit = {},
    onTaskDelete: (ReceiptItem) -> Unit = {}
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No upcoming return deadlines.\nScan a receipt to get started!",
                    color = Color(0xFF154E56).copy(alpha = 0.6f),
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
                displayTasks.forEach { task ->
                    SwipeableTaskItem(
                        key = task.id,
                        onEdit = { onTaskEdit(task) },
                        onDelete = { onTaskDelete(task) }
                    ) {
                        TaskListItem(
                            task = task.toUiModel(currentDate, remindersDaysBefore),
                            onTaskClick = { onTaskClick(task) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

fun ReceiptItem.toUiModel(currentDate: LocalDate, remindersDaysBefore: Int = 3): TaskListItemData {
    val daysUntil = ChronoUnit.DAYS.between(currentDate, this.returnDeadlineDate)
    val status = when {
        this.isReturned -> "Returned"
        daysUntil < 0 -> "Return window expired"
        daysUntil == 0L -> "Return by Today"
        daysUntil == 1L -> "Return by Tomorrow"
        else -> "Return within $daysUntil Days"
    }

    val deadlineFormatter = DateTimeFormatter.ofPattern("MMM dd")
    val dateStr = this.returnDeadlineDate.format(deadlineFormatter)

    val priceText = "$${String.format(java.util.Locale.US, "%.2f", this.totalPrice)}"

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
    val layers = getCalculatedCoverageLayers()
    val activeWarranty = layers.find { 
        it.type != com.snapreturn.app.domain.model.CoverageType.RETAILER_RETURN && 
        !currentDate.isBefore(it.startDate) && !currentDate.isAfter(it.expiryDate) 
    }
    
    if (activeWarranty != null) {
        val daysUntilWarranty = ChronoUnit.DAYS.between(currentDate, activeWarranty.expiryDate)
        val label = when(activeWarranty.type) {
            com.snapreturn.app.domain.model.CoverageType.STORE_PROTECTION_PLAN -> "Store Plan"
            com.snapreturn.app.domain.model.CoverageType.CREDIT_CARD_EXTENDED -> "CC Extension"
            else -> "Warranty"
        }
        warrantyStatus = "Active $label ($daysUntilWarranty days left)"
        warrantyDateStr = activeWarranty.expiryDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))
    } else if (this.hasWarranty) {
        // Fallback for expired or not-yet-started warranties
        val latestExpiry = layers.filter { it.type != com.snapreturn.app.domain.model.CoverageType.RETAILER_RETURN }
            .map { it.expiryDate }.maxOrNull()
        
        if (latestExpiry != null && currentDate.isAfter(latestExpiry)) {
            warrantyStatus = "Expired Warranty"
            warrantyDateStr = latestExpiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))
        }
    }

    return TaskListItemData(
        id = this.id,
        icon = if (this.isReturned) Icons.Default.CheckCircle else categoryIcon,
        title = this.itemName,
        status = status,
        amount = priceText,
        notificationCount = if (daysUntil <= 1 && !this.isReturned) 1 else 0,
        isOverdue = daysUntil <= remindersDaysBefore && !this.isReturned,
        merchantName = this.merchantName,
        deadlineDate = dateStr,
        hasWarranty = this.hasWarranty,
        warrantyStatus = warrantyStatus,
        warrantyDate = warrantyDateStr
    )
}

val TaskCardMetallicGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFFFFFFF), // Bright top edge specular reflection
        Color(0xFFE5E8ED), // Light upper silver
        Color(0xFFC4C9D3), // Mid-tone brushed aluminum
        Color(0xFFB0B5C0)  // Darker base edge
    )
)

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
    val warrantyDate: String? = null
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
    content: @Composable () -> Unit
) {
    var showDeleteConfirm by remember(key) { mutableStateOf(false) }
    val offsetX = remember(key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var componentSize by remember { mutableStateOf(IntSize.Zero) }
    
    // Thresholds: Swipe 70% of the item width to trigger
    val triggerThreshold = componentSize.width * 0.7f
    
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { 
                showDeleteConfirm = false
                scope.launch {
                    offsetX.animateTo(0f, tween(250))
                }
            },
            containerColor = Color.White,
            tonalElevation = 0.dp,
            title = { Text("Delete Item") },
            text = { Text("Are you sure you want to delete this item and its receipt? This action cannot be undone.") },
            confirmButton = {
                TextButton(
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
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFD32F2F))
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { 
                    showDeleteConfirm = false
                    scope.launch {
                        offsetX.animateTo(0f, tween(250))
                    }
                }) {
                    Text("Cancel")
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
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        } else if (offsetX.value > 0) {
            // Teal edit background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .matchParentSize()
                    .background(Color(0xFF154E56), shape = RoundedCornerShape(20.dp))
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        
        // Swipeable content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(key) {
                    detectHorizontalDragGestures(
                        onDragCancel = {
                            scope.launch { offsetX.animateTo(0f) }
                        },
                        onDragEnd = {
                            scope.launch {
                                when {
                                    offsetX.value < -triggerThreshold -> {
                                        // Swipe Left -> Delete
                                        showDeleteConfirm = true
                                        offsetX.animateTo(0f, tween(250))
                                    }
                                    offsetX.value > triggerThreshold -> {
                                        // Swipe Right -> Edit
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
                                val newOffset = offsetX.value + dragAmount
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
    val cardShape = RoundedCornerShape(16.dp)

    Surface(
        onClick = onTaskClick,
        shape = cardShape,
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.Black.copy(alpha = 0.05f)),
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (task.merchantName != null) {
                Surface(
                    color = Color(0xFF80E8B8).copy(alpha = 0.1f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = task.merchantName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF154E56),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF111827),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = task.amount,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF154E56),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            
            Spacer(modifier = Modifier.height(6.dp))
            
            val deadlineText = if (task.deadlineDate != null) {
                "${task.status} (${task.deadlineDate})"
            } else {
                task.status
            }
            
            Text(
                text = deadlineText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (task.isOverdue) Color(0xFFE11D48) else if (task.status == "Returned") Color(
                    0xFF00B259
                ) else Color(0xFF6B7280)
            )

            if (task.hasWarranty && task.warrantyStatus != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🛡️", fontSize = 12.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = task.warrantyStatus,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (task.warrantyStatus.startsWith("Active")) Color(0xFF154E56) else Color(0xFF6B7280)
                        )
                    }
                    
                    if (task.warrantyDate != null) {
                        Text(
                            text = "(${task.warrantyDate})",
                            fontSize = 11.sp,
                            color = Color(0xFF6B7280)
                        )
                    }
                }
            }
        }
    }
}

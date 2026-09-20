package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import com.davidkirsch.snapreturn.presentation.ui.components.SwipeableTaskItem
import com.davidkirsch.snapreturn.presentation.ui.components.TaskListItem
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmptyStateViewModel

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

@Stable
class DragAndDropState(
    val viewModel: EmptyStateViewModel
) {
    var draggingItem by mutableStateOf<ReceiptItem?>(null)
    var dragOffset by mutableStateOf(Offset.Zero)
    var currentTargetCategory by mutableStateOf<String?>(null)
    var itemWidth by mutableStateOf(0)
    
    val categoryBounds = mutableMapOf<String, androidx.compose.ui.geometry.Rect>()

    fun startDragging(item: ReceiptItem, initialPosition: Offset, width: Int) {
        draggingItem = item
        dragOffset = initialPosition
        itemWidth = width
    }

    fun updateDrag(delta: Offset) {
        dragOffset += delta
        val checkPoint = dragOffset + Offset(itemWidth / 2f, 40f)
        val target = categoryBounds.entries.find { it.value.contains(checkPoint) }?.key
        currentTargetCategory = if (target == "Expired Items" || target == "Returned Items") null else target
    }

    fun stopDragging() {
        val item = draggingItem
        val target = currentTargetCategory
        if (item != null && target != null && item.category != target) {
            viewModel.moveTaskToCategory(item, target)
        }
        draggingItem = null
        dragOffset = Offset.Zero
        currentTargetCategory = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    viewModel: EmptyStateViewModel,
    currentDate: LocalDate = LocalDate.now(),
    remindersDaysBefore: Int = 3,
    subscriptionTier: SubscriptionTier = SubscriptionTier.FREE,
    showAddCategoryDialog: Boolean = false,
    onDismissAddCategoryDialog: () -> Unit = {},
    onTaskClick: (ReceiptItem) -> Unit,
    onTaskEdit: (ReceiptItem) -> Unit = {}
) {
    val tasks by viewModel.tasks.collectAsState()
    val sessionCategories by viewModel.sessionCategories.collectAsState()
    val dragAndDropState = remember { DragAndDropState(viewModel) }
    val listState = rememberLazyListState()
    
    var rootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val groupedTasks = remember(tasks, sessionCategories, dragAndDropState.draggingItem, currentDate) {
        val groups = tasks.groupBy { item ->
            when {
                item.isReturned || item.category == "Returned Items" -> "Returned Items"
                item.returnDeadlineDate != null && item.returnDeadlineDate!!.isBefore(currentDate) -> "Expired Items"
                else -> item.category.lowercase().replaceFirstChar { it.uppercase() }
            }
        }.toMutableMap()
        
        if (dragAndDropState.draggingItem != null) {
            sessionCategories.forEach { category ->
                val formatted = category.lowercase().replaceFirstChar { it.uppercase() }
                if (!groups.containsKey(formatted)) {
                    groups[formatted] = emptyList()
                }
            }
        }
        
        groups.toSortedMap { a, b ->
            val weight = mapOf("Expired Items" to 1, "Returned Items" to 2)
            val wa = weight[a] ?: 0
            val wb = weight[b] ?: 0
            if (wa != wb) wa.compareTo(wb) else a.compareTo(b)
        }
    }

    if (showAddCategoryDialog) {
        var newCategoryName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissAddCategoryDialog,
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            title = { Text("New Category", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newCategoryName.isNotBlank()) {
                            viewModel.addSessionCategory(newCategoryName)
                            onDismissAddCategoryDialog()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.Black
                    )
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAddCategoryDialog) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onGloballyPositioned { rootCoordinates = it }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (tasks.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No items scanned yet.\nScan a receipt to see categories!",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp, top = 16.dp)
                ) {
                    groupedTasks.forEach { (category, items) ->
                        item(key = category) {
                            CategorySection(
                                category = category,
                                items = items,
                                currentDate = currentDate,
                                dragAndDropState = dragAndDropState,
                                rootCoordinates = rootCoordinates,
                                onTaskClick = onTaskClick,
                                onTaskEdit = onTaskEdit,
                                onTaskDelete = { viewModel.deleteTask(it) },
                                remindersDaysBefore = remindersDaysBefore,
                                subscriptionTier = subscriptionTier
                            )
                        }
                    }
                }
            }
        }

        // Draggable Overlay
        dragAndDropState.draggingItem?.let { item ->
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            dragAndDropState.dragOffset.x.roundToInt(),
                            dragAndDropState.dragOffset.y.roundToInt()
                        )
                    }
                    .width(androidx.compose.ui.unit.Dp(dragAndDropState.itemWidth.toFloat() / 2.75f))
                    .graphicsLayer {
                        alpha = 0.9f
                        scaleX = 1.05f
                        scaleY = 1.05f
                        shadowElevation = 12.dp.toPx()
                    }
            ) {
                TaskListItem(
                    task = item.toUiModel(currentDate, remindersDaysBefore, subscriptionTier = subscriptionTier),
                    onTaskClick = {}
                )
            }
        }
    }
}

@Composable
fun CategorySection(
    category: String,
    items: List<ReceiptItem>,
    currentDate: LocalDate,
    dragAndDropState: DragAndDropState,
    rootCoordinates: LayoutCoordinates?,
    onTaskClick: (ReceiptItem) -> Unit,
    onTaskEdit: (ReceiptItem) -> Unit,
    onTaskDelete: (ReceiptItem) -> Unit,
    remindersDaysBefore: Int = 3,
    subscriptionTier: SubscriptionTier = SubscriptionTier.FREE
) {
    var expanded by remember { mutableStateOf(category != "Expired Items" && category != "Returned Items") }
    val isTarget = dragAndDropState.currentTargetCategory == category

    val categoryColor = when (category) {
        "Expired Items" -> Color(0xFFE11D48)
        "Returned Items" -> Color(0xFF059669)
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isTarget) categoryColor.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isTarget) 4.dp else 1.dp),
        border = if (isTarget) BorderStroke(1.dp, categoryColor) else null,
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                rootCoordinates?.let { root ->
                    val rect = root.localBoundingBoxOf(coordinates)
                    dragAndDropState.categoryBounds[category] = rect
                }
            }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = category,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Badge(
                        containerColor = categoryColor.copy(alpha = 0.1f),
                        contentColor = categoryColor
                    ) {
                        Text(
                            text = items.size.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.forEach { item ->
                        var itemCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                        val isLocked = category == "Expired Items" || category == "Returned Items"
                        
                        SwipeableTaskItem(
                            key = item.id,
                            onEdit = { onTaskEdit(item) },
                            onDelete = { onTaskDelete(item) }
                        ) {
                            TaskListItem(
                                task = item.toUiModel(currentDate, remindersDaysBefore, subscriptionTier = subscriptionTier),
                                onTaskClick = { onTaskClick(item) },
                                modifier = Modifier
                                    .onGloballyPositioned { itemCoordinates = it }
                                    .then(
                                        if (!isLocked) {
                                            Modifier.pointerInput(item) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = { _ ->
                                                        itemCoordinates?.let { coords ->
                                                            rootCoordinates?.let { root ->
                                                                val positionInRoot = root.localPositionOf(coords, Offset.Zero)
                                                                dragAndDropState.startDragging(item, positionInRoot, coords.size.width)
                                                            }
                                                        }
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragAndDropState.updateDrag(dragAmount)
                                                    },
                                                    onDragEnd = { dragAndDropState.stopDragging() },
                                                    onDragCancel = { dragAndDropState.stopDragging() }
                                                )
                                            }
                                        } else Modifier
                                    )
                                    .graphicsLayer {
                                        alpha = if (dragAndDropState.draggingItem?.id == item.id) 0.3f else 1f
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ReceiptItem.toUiModel(
    currentDate: LocalDate, 
    remindersDaysBefore: Int = 3,
    subscriptionTier: SubscriptionTier = SubscriptionTier.FREE
): com.davidkirsch.snapreturn.presentation.ui.components.TaskListItemData {
    val deadline = this.returnDeadlineDate
    val daysUntil = deadline?.let { ChronoUnit.DAYS.between(currentDate, it) }
    val status = when {
        this.isReturned -> "Returned"
        // A verified 0-day policy means the item was confirmed non-returnable,
        // distinct from an unknown or expired window.
        this.returnPolicyDays == 0 -> "No Returns Accepted"
        daysUntil == null -> "Return window unknown"
        daysUntil < 0 -> "Overdue"
        daysUntil == 0L -> "Return by Today"
        daysUntil == 1L -> "Return by Tomorrow"
        else -> "Return within $daysUntil Days"
    }

    val formattedPrice = CurrencyFormatter.format(this.totalPrice, this.currency)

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
            val latestExpiry = layers.filter { it.type != com.davidkirsch.snapreturn.domain.model.CoverageType.RETAILER_RETURN }
                .map { it.expiryDate }.maxOrNull()
            
            if (latestExpiry != null && currentDate.isAfter(latestExpiry)) {
                warrantyStatus = "Expired Warranty"
                warrantyDateStr = latestExpiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))
            }
        }
    }

    return com.davidkirsch.snapreturn.presentation.ui.components.TaskListItemData(
        id = this.id,
        icon = if (this.isReturned) Icons.Default.CheckCircle else categoryIcon,
        title = this.itemName,
        status = status,
        amount = formattedPrice,
        notificationCount = if ((daysUntil ?: Long.MAX_VALUE) <= 1 && !this.isReturned) 1 else 0,
        isOverdue = (daysUntil ?: Long.MAX_VALUE) <= remindersDaysBefore && !this.isReturned,
        merchantName = this.merchantName,
        deadlineDate = if (this.isReturned && this.returnedAt != null) {
            Instant.ofEpochMilli(this.returnedAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(DateTimeFormatter.ofPattern("MMM dd"))
        } else {
            deadline?.format(DateTimeFormatter.ofPattern("MMM dd")) ?: "Unknown"
        },
        hasWarranty = this.hasWarranty,
        warrantyStatus = warrantyStatus,
        warrantyDate = warrantyDateStr,
        lastAlertedPrice = this.lastAlertedPrice,
        lastAlertedMerchant = this.lastAlertedMerchant,
        unitPrice = this.unitPrice,
        isReturnWindowActive = !this.isReturned && (deadline != null && !currentDate.isAfter(deadline)),
        isProTier = subscriptionTier == SubscriptionTier.PRO,
        merchantFaviconUrl = this.merchantFaviconUrl
    )
}

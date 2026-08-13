package com.snapreturn.app.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalGroceryStore
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapreturn.app.domain.model.ReceiptItem
import com.snapreturn.app.presentation.ui.components.SwipeableTaskItem
import com.snapreturn.app.presentation.ui.components.TaskListItem
import com.snapreturn.app.presentation.ui.viewmodel.EmptyStateViewModel
import com.snapreturn.app.ui.theme.TextDark
import com.snapreturn.app.ui.theme.TextMuted
import java.time.LocalDate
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
        // Check middle of the dragged item for target category
        val checkPoint = dragOffset + Offset(itemWidth / 2f, 40f)
        val target = categoryBounds.entries.find { it.value.contains(checkPoint) }?.key
        // Do not allow "Expired Items" or "Returned Items" as a drop target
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
                item.category == "Returned Items" -> "Returned Items"
                item.returnDeadlineDate.isBefore(currentDate) -> "Expired Items"
                else -> item.category.lowercase().replaceFirstChar { it.uppercase() }
            }
        }.toMutableMap()
        
        // Show empty session categories ONLY while dragging, so they can be targets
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
            title = { Text("New Category") },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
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
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF287983))
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAddCategoryDialog) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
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
                        color = Color.White,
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
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 100.dp, top = 32.dp)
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
                                remindersDaysBefore = remindersDaysBefore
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
                    .width(androidx.compose.ui.unit.Dp(dragAndDropState.itemWidth.toFloat() / 2.75f)) // Convert px back to dp roughly for the visual scale
                    .graphicsLayer {
                        alpha = 0.9f
                        scaleX = 1.05f
                        scaleY = 1.05f
                        shadowElevation = 12.dp.toPx()
                    }
            ) {
                TaskListItem(
                    task = item.toUiModel(currentDate, remindersDaysBefore),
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
    remindersDaysBefore: Int = 3
) {
    var expanded by remember { mutableStateOf(category != "Expired Items" && category != "Returned Items") }
    val isTarget = dragAndDropState.currentTargetCategory == category

    val categoryColor = when (category) {
        "Expired Items" -> Color(0xFFE11D48)
        "Returned Items" -> Color(0xFF059669)
        else -> Color(0xFF23767E)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(if (isTarget) categoryColor.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.12f))
            .border(
                width = 1.dp,
                color = if (isTarget) categoryColor.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.15f),
                shape = RoundedCornerShape(22.dp)
            )
            .onGloballyPositioned { coordinates ->
                rootCoordinates?.let { root ->
                    val rect = root.localBoundingBoxOf(coordinates)
                    dragAndDropState.categoryBounds[category] = rect
                }
            }
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = category,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(10.dp))
                Badge(
                    containerColor = categoryColor,
                    contentColor = Color.White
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
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { item ->
                    var itemCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                    
                    val isLocked = category == "Expired Items" || category == "Returned Items"
                    
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { itemCoordinates = it }
                            .then(
                                if (!isLocked) {
                                    Modifier.pointerInput(item) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { _ ->
                                                itemCoordinates?.let { coords ->
                                                    rootCoordinates?.let { root ->
                                                        val positionInRoot = root.localPositionOf(coords, Offset.Zero)
                                                        dragAndDropState.startDragging(
                                                            item,
                                                            positionInRoot,
                                                            coords.size.width
                                                        )
                                                    }
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragAndDropState.updateDrag(dragAmount)
                                            },
                                            onDragEnd = {
                                                dragAndDropState.stopDragging()
                                            },
                                            onDragCancel = {
                                                dragAndDropState.stopDragging()
                                            }
                                        )
                                    }
                                } else Modifier
                            )
                            .graphicsLayer {
                                alpha = if (dragAndDropState.draggingItem?.id == item.id) 0.3f else 1f
                            }
                    ) {
                        SwipeableTaskItem(
                            key = item.id,
                            onEdit = { onTaskEdit(item) },
                            onDelete = { onTaskDelete(item) }
                        ) {
                            TaskListItem(
                                task = item.toUiModel(currentDate, remindersDaysBefore),
                                onTaskClick = { onTaskClick(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ReceiptItem.toUiModel(currentDate: LocalDate, remindersDaysBefore: Int = 3): com.snapreturn.app.presentation.ui.components.TaskListItemData {
    val daysUntil = ChronoUnit.DAYS.between(currentDate, this.returnDeadlineDate)
    val status = when {
        this.isReturned -> "Returned"
        daysUntil < 0 -> "Overdue"
        daysUntil == 0L -> "Return by Today"
        daysUntil == 1L -> "Return by Tomorrow"
        else -> "Return within $daysUntil Days"
    }

    val formattedPrice = if (this.totalPrice > 0.0) {
        "$${String.format("%.2f", this.totalPrice)}"
    } else {
        "$0.00"
    }

    val categoryIcon = when (this.category.lowercase()) {
        "clothing" -> Icons.Default.Checkroom
        "electronics" -> Icons.Default.Devices
        "jewelry" -> Icons.Default.Diamond
        "accessories" -> Icons.Default.Watch
        "home" -> Icons.Default.Home
        "groceries" -> Icons.Default.LocalGroceryStore
        else -> Icons.Default.ShoppingCart
    }

    return com.snapreturn.app.presentation.ui.components.TaskListItemData(
        id = this.id,
        icon = if (this.isReturned) Icons.Default.CheckCircle else categoryIcon,
        title = this.itemName,
        status = status,
        amount = formattedPrice,
        notificationCount = if (daysUntil <= 1 && !this.isReturned) 1 else 0,
        isOverdue = daysUntil <= remindersDaysBefore && !this.isReturned
    )
}

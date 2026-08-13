package com.snapreturn.app.presentation.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
                    color = Color(0xFF4D4D4D),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                displayTasks.forEach { task ->
                    key(task.id) {
                        SwipeableTaskItem(
                            onEdit = { onTaskEdit(task) },
                            onDelete = { onTaskDelete(task) }
                        ) {
                            TaskListItem(
                                task = task.toUiModel(currentDate),
                                onTaskClick = { onTaskClick(task) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ReceiptItem.toUiModel(currentDate: LocalDate): TaskListItemData {
    val daysUntil = ChronoUnit.DAYS.between(currentDate, this.returnDeadlineDate)
    val status = when {
        this.isReturned -> "Returned"
        daysUntil < 0 -> "Overdue"
        daysUntil == 0L -> "Return by Today"
        daysUntil == 1L -> "Return by Tomorrow"
        else -> "Return within $daysUntil Days"
    }

    // Ensure valid price formatting without precision drift
    val formattedPrice = if (this.totalPrice > 0.0) {
        "$${String.format("%.2f", this.totalPrice)}"
    } else {
        "$0.00"
    }

    return TaskListItemData(
        id = this.id,
        icon = if (this.isReturned) Icons.Default.CheckCircle else Icons.Default.ShoppingCart,
        title = this.itemName,
        status = status,
        amount = formattedPrice,
        notificationCount = if (daysUntil <= 1 && !this.isReturned) 1 else 0,
        isOverdue = daysUntil <= 3 && !this.isReturned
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
    val isOverdue: Boolean = false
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
    onEdit: () -> Unit = {},
    onDelete: () -> Unit,
    content: @Composable () -> Unit
) {
    var isDeleted by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val offsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val deleteThreshold = -200f // Swipe 200dp left to trigger delete
    val editThreshold = 200f   // Swipe 200dp right to trigger edit
    
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { 
                showDeleteConfirm = false
                scope.launch {
                    offsetX.animateTo(0f, tween(200))
                }
            },
            title = { Text("Delete Item") },
            text = { Text("Are you sure you want to delete this item and its receipt? This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = -2000f, // Off screen
                                animationSpec = tween(durationMillis = 200)
                            )
                            isDeleted = true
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
                        offsetX.animateTo(0f, tween(200))
                    }
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    AnimatedVisibility(
        visible = !isDeleted,
        exit = shrinkVertically(animationSpec = tween(300)) + fadeOut(animationSpec = tween(300))
    ) {
        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            // Backgrounds based on swipe direction
            if (offsetX.value < 0) {
                // Red delete background
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .matchParentSize()
                        .background(Color(0xFFD32F2F), shape = RoundedCornerShape(18.dp))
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
                        .background(Color(0xFF287983), shape = RoundedCornerShape(18.dp))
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
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    if (offsetX.value < deleteThreshold) {
                                        // Trigger delete confirm instead of immediate delete
                                        showDeleteConfirm = true
                                    } else if (offsetX.value > editThreshold) {
                                        // Swipe past edit threshold
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = tween(durationMillis = 200)
                                        )
                                        onEdit()
                                    } else {
                                        // Snap back
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = tween(durationMillis = 200)
                                        )
                                    }
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch {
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
}

@Composable
fun TaskListItem(
    task: TaskListItemData,
    onTaskClick: () -> Unit = {}
) {
    val cardShape = RoundedCornerShape(14.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(TaskTileBackground)
            .clickable(onClick = onTaskClick)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Cart Icon Box
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(Color.White.copy(alpha = 0.8f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = task.icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = TextMuted
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Task Name and Due Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = task.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = task.status,
                    fontSize = 11.sp,
                    fontWeight = if (task.isOverdue) FontWeight.Bold else FontWeight.Normal,
                    color = if (task.isOverdue) Color(0xFFD32F2F) else TextMuted
                )
            }

            // Price Text
            Text(
                text = task.amount,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )
        }
    }
}

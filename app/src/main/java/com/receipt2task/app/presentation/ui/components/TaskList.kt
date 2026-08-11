package com.receipt2task.app.presentation.ui.components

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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import com.receipt2task.app.domain.model.ReceiptItem
import com.receipt2task.app.ui.theme.TaskTileBackground
import com.receipt2task.app.ui.theme.TextDark
import com.receipt2task.app.ui.theme.TextMuted
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

@Composable
fun TaskListSection(
    tasks: List<ReceiptItem> = emptyList(),
    limit: Int? = null,
    onTaskClick: (ReceiptItem) -> Unit = {},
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "My Tasks",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE8E8E8)
            )
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = "View All Tasks",
                modifier = Modifier.size(24.dp),
                tint = Color(0xFFB0B0B0)
            )
        }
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
                    color = Color(0xFFB0B0B0),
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
                            onDelete = { onTaskDelete(task) }
                        ) {
                            TaskListItem(
                                task = task.toUiModel(),
                                onTaskClick = { onTaskClick(task) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ReceiptItem.toUiModel(): TaskListItemData {
    val daysUntil = ChronoUnit.DAYS.between(LocalDate.now(), this.returnDeadlineDate)
    val status = when {
        daysUntil < 0 -> "Overdue"
        daysUntil == 0L -> "Due Today"
        daysUntil == 1L -> "Due Tomorrow"
        else -> "Due in $daysUntil Days"
    }

    // Ensure valid price formatting without precision drift
    val formattedPrice = if (this.totalPrice > 0.0) {
        "$${String.format("%.2f", this.totalPrice)}"
    } else {
        "$0.00"
    }

    return TaskListItemData(
        id = this.id,
        icon = Icons.Default.ShoppingCart,
        title = this.itemName,
        status = status,
        amount = formattedPrice,
        notificationCount = if (daysUntil <= 1) 1 else 0,
        isOverdue = daysUntil <= 3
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
    onDelete: () -> Unit,
    content: @Composable () -> Unit
) {
    var isDeleted by remember { mutableStateOf(false) }
    val offsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val swipeThreshold = -200f // Swipe 200dp left to trigger delete
    
    AnimatedVisibility(
        visible = !isDeleted,
        exit = shrinkVertically(animationSpec = tween(300)) + fadeOut(animationSpec = tween(300))
    ) {
        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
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
            
            // Swipeable content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    if (offsetX.value < swipeThreshold) {
                                        // Swipe past threshold - delete
                                        offsetX.animateTo(
                                            targetValue = -size.width.toFloat(),
                                            animationSpec = tween(durationMillis = 200)
                                        )
                                        isDeleted = true
                                        onDelete()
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
                                    // Only allow left swipe
                                    val newOffset = (offsetX.value + dragAmount).coerceAtMost(0f)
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
                    color = TextMuted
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

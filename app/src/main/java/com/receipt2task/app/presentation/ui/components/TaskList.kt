package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TaskListSection() {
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

        // Use Column instead of LazyColumn (parent is already scrollable)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PLACEHOLDER_TASKS.forEach { task ->
                TaskListItem(task = task)
            }
        }
    }
}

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
fun TaskListItem(task: TaskListItemData) {
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .shadow(
                elevation = 6.dp,
                shape = shape,
                clip = true // Clips the shadow bounds so it doesn't bleed inside
            )
            .background(
                brush = MetallicCardGradient,
                shape = shape
            )
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.6f), // Clean subtle highlight edge
                shape = shape
            )
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Icon
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        color = Color(0xFF28324A),
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = task.icon,
                    contentDescription = task.title,
                    modifier = Modifier.size(22.dp),
                    tint = Color.White
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Center: Title and Status
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = task.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E2022),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = task.status,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (task.isOverdue) Color(0xFFD32F2F) else Color(0xFF5A6065)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Right: Amount and Notification Badge
            Column(
                modifier = Modifier.wrapContentWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = task.amount,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E2022)
                )

                if (task.notificationCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .background(
                                color = Color(0xFFD32F2F),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = task.notificationCount.toString(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

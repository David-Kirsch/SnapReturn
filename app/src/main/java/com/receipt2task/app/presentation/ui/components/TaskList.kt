package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.background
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
    val notificationCount: Int
)

val PLACEHOLDER_TASKS = listOf(
    TaskListItemData(
        id = "1",
        icon = Icons.Default.ShoppingCart,
        title = "Office Supplies - Target",
        status = "Due Today",
        amount = "$124.50",
        notificationCount = 2
    ),
    TaskListItemData(
        id = "2",
        icon = Icons.Default.Favorite,
        title = "Groceries - Whole Foods",
        status = "Due in 3 days",
        amount = "$89.99",
        notificationCount = 1
    ),
    TaskListItemData(
        id = "3",
        icon = Icons.Default.Settings,
        title = "Electronics - Best Buy",
        status = "Due in 15 days",
        amount = "$299.00",
        notificationCount = 0
    )
)

@Composable
fun TaskListItem(task: TaskListItemData) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .background(
                color = Color(0xFFC0C5D0),
                shape = RoundedCornerShape(12.dp)
            )
            .shadow(
                elevation = 4.dp,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = Color(0xFF3A4563),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clip(RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = task.icon,
                    contentDescription = task.title,
                    modifier = Modifier.size(24.dp),
                    tint = Color(0xFFE8E8E8)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = task.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1A1A1A),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = task.status,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF666666)
                    )

                    Text(
                        text = "•",
                        fontSize = 11.sp,
                        color = Color(0xFFB0B0B0)
                    )

                    Text(
                        text = task.amount,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF333333)
                    )
                }
            }

            if (task.notificationCount > 0) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(
                            color = Color(0xFFFF6B35),
                            shape = CircleShape
                        )
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = task.notificationCount.toString(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

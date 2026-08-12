package com.receipt2task.app.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receipt2task.app.domain.model.ReceiptItem
import com.receipt2task.app.presentation.ui.components.TaskListItem
import com.receipt2task.app.presentation.ui.viewmodel.EmptyStateViewModel
import com.receipt2task.app.ui.theme.TextDark
import com.receipt2task.app.ui.theme.TextMuted
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    viewModel: EmptyStateViewModel,
    currentDate: LocalDate = LocalDate.now(),
    onTaskClick: (ReceiptItem) -> Unit
) {
    val tasks by viewModel.tasks.collectAsState()
    
    val groupedTasks = remember(tasks) {
        tasks.groupBy { it.category.lowercase().replaceFirstChar { it.uppercase() } }
            .toSortedMap()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (tasks.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No items scanned yet.\nScan a receipt to see categories!",
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 100.dp, top = 32.dp)
            ) {
                groupedTasks.forEach { (category, items) ->
                    item {
                        CategorySection(
                            category = category,
                            items = items,
                            currentDate = currentDate,
                            onTaskClick = onTaskClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategorySection(
    category: String,
    items: List<ReceiptItem>,
    currentDate: LocalDate,
    onTaskClick: (ReceiptItem) -> Unit
) {
    var expanded by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x80BDE0E2))
            .padding(12.dp)
    ) {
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
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Spacer(modifier = Modifier.width(8.dp))
                Badge(
                    containerColor = Color(0xFF287983),
                    contentColor = Color.White
                ) {
                    Text(items.size.toString())
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = TextMuted
            )
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { item ->
                    TaskListItem(
                        task = item.toUiModel(currentDate),
                        onTaskClick = { onTaskClick(item) }
                    )
                }
            }
        }
    }
}

private fun ReceiptItem.toUiModel(currentDate: LocalDate): com.receipt2task.app.presentation.ui.components.TaskListItemData {
    val daysUntil = ChronoUnit.DAYS.between(currentDate, this.returnDeadlineDate)
    val status = when {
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

    return com.receipt2task.app.presentation.ui.components.TaskListItemData(
        id = this.id,
        icon = Icons.Default.ShoppingCart,
        title = this.itemName,
        status = status,
        amount = formattedPrice,
        notificationCount = if (daysUntil <= 1) 1 else 0,
        isOverdue = daysUntil <= 3
    )
}

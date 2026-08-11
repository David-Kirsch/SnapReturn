package com.receipt2task.app.presentation.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receipt2task.app.domain.model.ReceiptItem
import com.receipt2task.app.presentation.ui.components.BottomNavigationBar
import com.receipt2task.app.presentation.ui.components.TaskDetailEditCard
import com.receipt2task.app.presentation.ui.components.TaskListSection
import com.receipt2task.app.presentation.ui.components.TopNavigationBar
import com.receipt2task.app.presentation.ui.viewmodel.EmptyStateViewModel
import com.receipt2task.app.ui.theme.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit

sealed interface PendingCalendarAction {
    data class SaveEdit(val task: ReceiptItem) : PendingCalendarAction
    data object BackfillAll : PendingCalendarAction
}

/**
 * EmptyStateScreen - Dashboard screen following the modern teal dashboard design.
 * Features top metric overview cards and a styled task activity section.
 */
@Composable
fun EmptyStateScreen(
    viewModel: EmptyStateViewModel
) {
    val selectedNavItem by viewModel.selectedNavigationItem.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val context = LocalContext.current

    var selectedTaskForEdit by remember { mutableStateOf<ReceiptItem?>(null) }
    var pendingAction by remember { mutableStateOf<PendingCalendarAction?>(null) }
    var permissionsAsked by rememberSaveable { mutableStateOf(false) }

    val currentTab = selectedNavItem?.id ?: "home"
    val scanNavItem = remember {
        NavigationItem(
            id = "scan",
            label = "Scan",
            icon = Icons.Filled.DocumentScanner,
            contentDescription = "Scan"
        )
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        when (val action = pendingAction) {
            is PendingCalendarAction.SaveEdit -> {
                viewModel.saveTaskEdits(action.task)
                selectedTaskForEdit = null
            }
            PendingCalendarAction.BackfillAll -> viewModel.syncMissingCalendarEvents()
            null -> Unit
        }
        pendingAction = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF339DA5), // Teal Background Start
                        Color(0xFF287983)  // Teal Background End
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            TopNavigationBar()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (currentTab) {
                    "home", "tasks" -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    start = 16.dp,
                                    top = 16.dp,
                                    end = 16.dp,
                                    bottom = 100.dp
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Expandable Task Edit Sheet
                            AnimatedVisibility(
                                visible = selectedTaskForEdit != null,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                selectedTaskForEdit?.let { task ->
                                    TaskDetailEditCard(
                                        task = task,
                                        onSaveTask = { updatedTask ->
                                            if (viewModel.hasCalendarPermissions()) {
                                                viewModel.saveTaskEdits(updatedTask)
                                                selectedTaskForEdit = null
                                            } else {
                                                pendingAction = PendingCalendarAction.SaveEdit(updatedTask)
                                                calendarPermissionLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.READ_CALENDAR,
                                                        Manifest.permission.WRITE_CALENDAR
                                                    )
                                                )
                                            }
                                        },
                                        onClose = {
                                            selectedTaskForEdit = null
                                        },
                                        onDelete = {
                                            viewModel.deleteTask(task)
                                            selectedTaskForEdit = null
                                        }
                                    )
                                }
                            }

                            // Dashboard Metrics Header Section
                            AnimatedVisibility(
                                visible = selectedTaskForEdit == null && currentTab == "home",
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                val totalTasks = tasks.size
                                val urgentTasks = tasks.count { item ->
                                    val daysUntil = ChronoUnit.DAYS.between(
                                        LocalDate.now(),
                                        item.returnDeadlineDate
                                    )
                                    daysUntil <= 3
                                }
                                
                                DashboardOverviewSection(
                                    totalTaskCount = totalTasks,
                                    urgentTaskCount = urgentTasks,
                                    onScanNewClick = {
                                        viewModel.updateSelectedNavItem(scanNavItem)
                                    }
                                )
                            }

                            // Glassmorphic Card Container for Recent Expenses
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Color(0x80BDE0E2))
                                    .padding(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = if (currentTab == "home") "Last Chance Returns" else "All Items",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F171B)
                                    )

                                    val filteredTasks = remember(tasks, currentTab) {
                                        if (currentTab == "home") {
                                            tasks.filter { item ->
                                                val daysUntil = ChronoUnit.DAYS.between(
                                                    LocalDate.now(),
                                                    item.returnDeadlineDate
                                                )
                                                daysUntil in 0..3
                                            }
                                        } else {
                                            tasks
                                        }
                                    }

                                    TaskListSection(
                                        tasks = filteredTasks,
                                        limit = null,
                                        onTaskClick = { task ->
                                            selectedTaskForEdit = task
                                        },
                                        onTaskDelete = { task ->
                                            viewModel.deleteTask(task)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    "scan" -> {
                        ScanScreen(
                            onReceiptScanned = {
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("home", "Home", Icons.Default.Home, "Home")
                                )
                            },
                            onBack = {
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("home", "Home", Icons.Default.Home, "Home")
                                )
                            }
                        )
                    }

                    "categories" -> {
                        PlaceholderScreen(
                            title = "Categories",
                            onBack = {
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("home", "Home", Icons.Default.Home, "Home")
                                )
                            }
                        )
                    }

                    "settings" -> {
                        PlaceholderScreen(
                            title = "Settings",
                            onBack = {
                                viewModel.updateSelectedNavItem(
                                    NavigationItem("home", "Home", Icons.Default.Home, "Home")
                                )
                            }
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            BottomNavigationBar(
                selectedItem = selectedNavItem,
                onNavigationItemClick = { item ->
                    viewModel.updateSelectedNavItem(item)
                }
            )
        }
    }
}

/**
 * Top Overview Section containing the Total Pending Tasks ring graph
 * and the Task Priority Overview pie chart.
 */
@Composable
private fun DashboardOverviewSection(
    totalTaskCount: Int,
    urgentTaskCount: Int,
    onScanNewClick: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val dashboardHeight = configuration.screenHeightDp.dp / 3
    val cardBackground = Color(0x99BDE0E2)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(dashboardHeight),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card 1: Total Pending Tasks
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(cardBackground)
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Urgent vs Total\nTasks",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F171B),
                    lineHeight = 16.sp
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    val urgentRatio = if (totalTaskCount > 0) {
                        urgentTaskCount.toFloat() / totalTaskCount.toFloat()
                    } else 0f
                    
                    Canvas(modifier = Modifier.size(130.dp)) {
                        // Background Track
                        drawArc(
                            color = Color.White.copy(alpha = 0.4f),
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                        )
                        
                        // Total Progress (Full length if > 0)
                        if (totalTaskCount > 0) {
                            drawArc(
                                color = Color(0xFF23767E),
                                startAngle = 135f,
                                sweepAngle = 270f,
                                useCenter = false,
                                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }

                        // Urgent Highlight
                        if (urgentTaskCount > 0) {
                            drawArc(
                                color = Color(0xFFF3AB55),
                                startAngle = 135f,
                                sweepAngle = 270f * urgentRatio,
                                useCenter = false,
                                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                    
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$urgentTaskCount",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFF3AB55)
                        )
                        Text(
                            text = "/ $totalTaskCount",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F171B)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF23767E))
                        .clickable { onScanNewClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Scan New",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Card 2: Task Priority Overview
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(cardBackground)
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Task Priority\nOverview",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F171B),
                    lineHeight = 20.sp
                )

                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(120.dp)) {
                        drawArc(Color(0xFF1E7582), startAngle = 0f, sweepAngle = 210f, useCenter = true)
                        drawArc(Color(0xFF88D0B3), startAngle = 210f, sweepAngle = 90f, useCenter = true)
                        drawArc(Color(0xFFF3AB55), startAngle = 300f, sweepAngle = 60f, useCenter = true)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendIndicator(Color(0xFF1E7582), "1")
                    LegendIndicator(Color(0xFF88D0B3), "2")
                    LegendIndicator(Color(0xFFF3AB55), "3")
                }
            }
        }
    }
}

@Composable
private fun LegendIndicator(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(2.dp))
        )
        Text(text = label, fontSize = 11.sp, color = Color(0xFF5A6E75))
    }
}

/**
 * Data class representing a navigation item for the bottom bar.
 */
data class NavigationItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val contentDescription: String
)
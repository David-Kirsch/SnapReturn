package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receipt2task.app.ui.theme.AccentTeal
import com.receipt2task.app.ui.theme.PieColor1
import com.receipt2task.app.ui.theme.PieColor2
import com.receipt2task.app.ui.theme.PieColor3

/**
 * Top Overview Section containing the Total Pending Tasks ring graph
 * and the Task Priority Overview pie chart.
 */
@Composable
fun DashboardOverviewSection(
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
                        drawArc(PieColor1, startAngle = 0f, sweepAngle = 210f, useCenter = true)
                        drawArc(PieColor2, startAngle = 210f, sweepAngle = 90f, useCenter = true)
                        drawArc(PieColor3, startAngle = 300f, sweepAngle = 60f, useCenter = true)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendIndicator(PieColor1, "1")
                    LegendIndicator(PieColor2, "2")
                    LegendIndicator(PieColor3, "3")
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

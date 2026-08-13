package com.snapreturn.app.presentation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapreturn.app.ui.theme.PieColor1
import com.snapreturn.app.ui.theme.PieColor2
import com.snapreturn.app.ui.theme.PieColor3
import java.util.Locale

/**
 * Sleek row of actions for common tasks.
 */
@Composable
fun QuickActionsRow(
    onScanClick: () -> Unit,
    onManualClick: () -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        QuickActionButton(
            label = "Scan",
            icon = Icons.Default.DocumentScanner,
            onClick = onScanClick,
            containerColor = Color(0xFF339DA5),
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            label = "Manual",
            icon = Icons.Default.Add,
            onClick = onManualClick,
            containerColor = Color.White.copy(alpha = 0.12f),
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            label = "Import",
            icon = Icons.Default.PhotoLibrary,
            onClick = onImportClick,
            containerColor = Color.White.copy(alpha = 0.12f),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun QuickActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        color = containerColor,
        border = if (containerColor != Color(0xFF339DA5)) 
                 androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)) 
                 else null,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

/**
 * Full-width Financial Summary card showing money saved vs money at risk.
 */
@Composable
fun FinancialImpactCard(
    activeValue: Double,
    recoveredValue: Double,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Money Recovered",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.7f),
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = "$${String.format(Locale.US, "%.2f", recoveredValue)}",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF059669) // Success Green
                )
            }
            
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(40.dp)
                    .background(Color.White.copy(alpha = 0.1f))
            )

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Pending Returns",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.7f),
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = "$${String.format(Locale.US, "%.2f", activeValue)}",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Horizontal scrolling category breakdown.
 */
@Composable
fun CategoryPulseSection(
    categoryCounts: Map<String, Int>,
    modifier: Modifier = Modifier
) {
    if (categoryCounts.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "By Category",
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(categoryCounts.toList()) { (category, count) ->
                Box(
                    modifier = Modifier
                        .width(110.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(18.dp))
                        .padding(14.dp)
                ) {
                    Column {
                        Text(
                            text = count.toString(),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = category,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Top Overview Section containing the Next Deadline Countdown
 * and the Price-based Priority pie chart.
 */
@Composable
fun DashboardOverviewSection(
    daysUntilNext: Int?,
    priorityCounts: Map<String, Int>,
    remindersDaysBefore: Int = 3
) {
    val configuration = LocalConfiguration.current
    val dashboardHeight = configuration.screenHeightDp.dp / 4.0f // More compact now
    val cardBackground = Color.White.copy(alpha = 0.15f)
    val cardBorder = Color.White.copy(alpha = 0.2f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(dashboardHeight),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Card 1: Next Deadline Countdown
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
                .background(cardBackground)
                .border(1.dp, cardBorder, RoundedCornerShape(24.dp))
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Next Deadline",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White.copy(alpha = 0.7f),
                    letterSpacing = 0.5.sp
                )
                
                Spacer(modifier = Modifier.height(8.dp))

                if (daysUntilNext != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (daysUntilNext < 0) "!" else daysUntilNext.toString(),
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Black,
                            color = when {
                                daysUntilNext <= 1 -> Color(0xFFF43F5E) // Red-pink
                                daysUntilNext <= remindersDaysBefore -> Color(0xFFF3AB55) // Orange based on user setting
                                else -> Color.White
                            }
                        )
                        Text(
                            text = when {
                                daysUntilNext < 0 -> "Overdue"
                                daysUntilNext == 0 -> "Today"
                                daysUntilNext == 1 -> "Day Left"
                                else -> "Days Left"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                } else {
                    Text(
                        text = "N/A",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.3f)
                    )
                }
            }
        }

        // Card 2: Price-based Priority Breakdown
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
                .background(cardBackground)
                .border(1.dp, cardBorder, RoundedCornerShape(24.dp))
                .padding(16.dp)
        ) {
            val totalPriorityItems = priorityCounts.values.sum()

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Priority",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White.copy(alpha = 0.7f),
                    letterSpacing = 0.5.sp
                )
                
                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (totalPriorityItems > 0) {
                        Canvas(modifier = Modifier.size(70.dp)) {
                            var startAngle = -90f
                            val hRatio = priorityCounts["H"]?.toFloat() ?: 0f
                            val mRatio = priorityCounts["M"]?.toFloat() ?: 0f
                            val lRatio = priorityCounts["L"]?.toFloat() ?: 0f
                            
                            val hSweep = (hRatio / totalPriorityItems) * 360f
                            val mSweep = (mRatio / totalPriorityItems) * 360f
                            val lSweep = (lRatio / totalPriorityItems) * 360f

                            if (hSweep > 0) {
                                drawArc(PieColor1, startAngle, hSweep, useCenter = true)
                                startAngle += hSweep
                            }
                            if (mSweep > 0) {
                                drawArc(PieColor2, startAngle, mSweep, useCenter = true)
                                startAngle += mSweep
                            }
                            if (lSweep > 0) {
                                drawArc(PieColor3, startAngle, lSweep, useCenter = true)
                            }
                        }
                    } else {
                        Text(
                            text = "No Items",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.3f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    LegendIndicator(PieColor1, "H")
                    LegendIndicator(PieColor2, "M")
                    LegendIndicator(PieColor3, "L")
                }
            }
        }
    }
}

@Composable
private fun LegendIndicator(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.padding(horizontal = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(2.dp))
        )
        Text(text = label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Bold)
    }
}

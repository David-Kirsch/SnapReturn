package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val MetallicCardGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFFFFFFF),
        Color(0xFFE8EBEF),
        Color(0xFFC0C5D0)
    )
)

val MetallicButtonGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFE6E9EE),
        Color(0xFFB0B5C0)
    )
)

@Composable
fun FeatureCard(onScanClick: () -> Unit = {}) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(28.dp), clip = true)
            .background(brush = MetallicCardGradient, shape = RoundedCornerShape(28.dp))
            .border(1.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(28.dp))
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HeroIllustration(modifier = Modifier.fillMaxWidth())

            Text(
                text = "Scan Your First Receipt",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E2022),
                textAlign = TextAlign.Center
            )

            Text(
                text = "Instantly create a task from a receipt.",
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = Color(0xFF5A6065),
                textAlign = TextAlign.Center
            )

            ScanActionButton(onScanClick = onScanClick)
        }
    }
}

@Composable
fun HeroIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(180.dp)
            .background(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFFE2E5EA), Color(0xFFC8CCD5))
                ),
                shape = RoundedCornerShape(16.dp)
            )
            .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp)
                    .width(110.dp)
                    .height(130.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(90.dp)
                        .height(100.dp)
                        .rotate(-8f)
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .border(1.dp, Color(0xFFD0D0D0), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(2) {
                            Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Color(0xFFE0E0E0)))
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(95.dp)
                        .height(110.dp)
                        .offset(x = 10.dp, y = 10.dp)
                        .rotate(4f)
                        .shadow(8.dp, RoundedCornerShape(8.dp))
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(3) {
                                Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Color(0xFFCCCCCC)))
                            }
                        }
                        Text(
                            text = "$",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF2B3240)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp, top = 20.dp)
                    .size(72.dp)
                    .shadow(8.dp, RoundedCornerShape(16.dp))
                    .background(Color(0xFF28324A), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Check",
                    modifier = Modifier.size(36.dp),
                    tint = Color(0xFF4CAF50)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-8).dp, y = 4.dp)
                    .size(52.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .shadow(6.dp, CircleShape)
                        .background(Color(0xFFFF6D3A), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Alerts",
                        modifier = Modifier.size(24.dp),
                        tint = Color.White
                    )
                }
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .align(Alignment.TopEnd)
                        .background(Color(0xFFD32F2F), CircleShape)
                        .border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "!",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun ScanActionButton(onScanClick: () -> Unit = {}) {
    Button(
        onClick = onScanClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .shadow(6.dp, RoundedCornerShape(14.dp))
            .background(brush = MetallicButtonGradient, shape = RoundedCornerShape(14.dp))
            .border(1.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Start Scanning",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E2022)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                imageVector = Icons.Default.PhotoCamera,
                contentDescription = "Camera",
                modifier = Modifier.size(20.dp),
                tint = Color(0xFF1E2022)
            )
        }
    }
}
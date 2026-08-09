package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FeatureCard(onScanClick: () -> Unit = {}) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(24.dp),
                clip = true
            )
            .background(
                color = Color(0xFFD8DBE1),
                shape = RoundedCornerShape(24.dp)
            )
            .padding(32.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            HeroIllustration(modifier = Modifier.fillMaxWidth())

            Text(
                text = "Scan Your First Receipt",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1A1A1A),
                textAlign = TextAlign.Center
            )

            Text(
                text = "Instantly create a task from a receipt.",
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = Color(0xFF666666),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))
            ScanActionButton(onScanClick = onScanClick)
        }
    }
}

@Composable
fun HeroIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(240.dp)
            .background(
                color = Color(0xFFF0F0F0),
                shape = RoundedCornerShape(16.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 32.dp)
                    .width(100.dp)
            ) {
                ReceiptItem(isTop = false)
                Spacer(modifier = Modifier.height((-8).dp))
                ReceiptItem(isTop = true)
            }

            ChecklistPanel(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 24.dp, bottom = 16.dp)
            )

            NotificationBadge(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 16.dp, end = 16.dp)
            )
        }
    }
}

@Composable
fun ReceiptItem(isTop: Boolean = false) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isTop) 80.dp else 90.dp)
            .background(
                color = Color.White,
                shape = RoundedCornerShape(8.dp)
            )
            .shadow(
                elevation = if (isTop) 6.dp else 2.dp,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0xFFE8E8E8))
                )
                if (it < 2) Spacer(modifier = Modifier.height(8.dp))
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "$",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF333333)
            )
        }
    }
}

@Composable
fun ChecklistPanel(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(80.dp)
            .background(
                color = Color(0xFF3A4563),
                shape = RoundedCornerShape(12.dp)
            )
            .shadow(elevation = 6.dp, shape = RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "Task Completed",
            modifier = Modifier.size(44.dp),
            tint = Color(0xFF4CAF50)
        )
    }
}

@Composable
fun NotificationBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(64.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .background(
                    color = Color(0xFFFF6B35),
                    shape = RoundedCornerShape(50)
                )
                .shadow(elevation = 8.dp, shape = RoundedCornerShape(50)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Notifications,
                contentDescription = "Notification",
                modifier = Modifier.size(28.dp),
                tint = Color.White
            )
        }

        Box(
            modifier = Modifier
                .size(20.dp)
                .background(
                    color = Color(0xFFE53935),
                    shape = RoundedCornerShape(50)
                )
                .shadow(elevation = 4.dp, shape = RoundedCornerShape(50))
                .align(Alignment.BottomEnd),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "!",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
fun ScanActionButton(onScanClick: () -> Unit = {}) {
    Button(
        onClick = onScanClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .shadow(
                elevation = 6.dp,
                shape = RoundedCornerShape(12.dp)
            ),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFFC0C0C0)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Start Scanning",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )

            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Camera",
                modifier = Modifier.size(20.dp),
                tint = Color(0xFF333333)
            )
        }
    }
}

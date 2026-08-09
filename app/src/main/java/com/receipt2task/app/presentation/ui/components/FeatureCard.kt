package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receipt2task.app.R

val MetallicCardGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFFFFFFF),
        Color(0xFFE8EBEF),
        Color(0xFFC0C5D0)
    )
)

// Brushed Steel Plate Gradient for Main Feature Card
val BrushedSteelCardGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFFFFFFF), // Top specular reflection
        Color(0xFFE8ECEF), // Upper light metal face
        Color(0xFFD0D5DD), // Mid-tone silver steel
        Color(0xFFB8BDC6)  // Bottom edge bevel shading
    )
)

// High-Contrast Button Gradient
val SteelPlateGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFF2F4F7),
        Color(0xFFDCDFE5),
        Color(0xFFBCC1CA),
        Color(0xFFA0A5B0)
    )
)

val MetallicButtonGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFE6E9EE),
        Color(0xFFB0B5C0)
    )
)

val MetallicBrushedGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFFCFCFC), // Top crisp specular highlight
        Color(0xFFE2E4E8), // Light upper silver
        Color(0xFFC4C8D0), // Mid-tone brushed steel
        Color(0xFFB5B9C2)  // Base bevel shading
    )
)


@Composable
fun FeatureCard(onScanClick: () -> Unit = {}) {
    val cardShape = RoundedCornerShape(32.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .shadow(
                elevation = 12.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = 0.4f),
                spotColor = Color.Black.copy(alpha = 0.5f)
            )
            .clip(cardShape)
            // Outer dark metallic rim stroke
            .border(
                width = 1.5.dp,
                color = Color(0xFF8A909A),
                shape = cardShape
            )
            .background(brush = BrushedSteelCardGradient)
            // Inner white specular rim highlight
            .padding(1.dp)
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.9f),
                shape = RoundedCornerShape(31.dp)
            )
            .padding(horizontal = 24.dp, vertical = 28.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // App Icon rendered directly on the card surface
            Image(
                painter = painterResource(id = R.drawable.icon),
                contentDescription = "Receipt2Task Hero Icon",
                contentScale = ContentScale.Crop, // Forces artwork to expand into the layout box
                modifier = Modifier
                    .fillMaxWidth(0.60f) // Controls width relative to card
                    .height(200.dp)      // Set desired visual height
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Scan Your First Receipt",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F1115),
                    textAlign = TextAlign.Center,
                    letterSpacing = (-0.5).sp
                )

                Text(
                    text = "Instantly create a task from a receipt.",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF4A505A),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            ScanActionButton(onScanClick = onScanClick)
        }
    }
}

@Composable
fun ScanActionButton(onScanClick: () -> Unit = {}) {
    val buttonShape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .shadow(
                elevation = 4.dp,
                shape = buttonShape,
                ambientColor = Color.Black.copy(alpha = 0.4f),
                spotColor = Color.Black.copy(alpha = 0.5f)
            )
            .clip(buttonShape)
            .border(
                width = 1.5.dp,
                color = Color(0xFF5E646E),
                shape = buttonShape
            )
            .background(brush = SteelPlateGradient)
            .padding(1.dp)
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.9f),
                shape = RoundedCornerShape(15.dp)
            )
            .clickable { onScanClick() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Start Scanning",
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0C0D10),
                letterSpacing = (-0.3).sp
            )

            Spacer(modifier = Modifier.width(14.dp))

            Icon(
                imageVector = Icons.Default.CameraAlt,
                contentDescription = "Camera",
                modifier = Modifier.size(26.dp),
                tint = Color(0xFF0C0D10)
            )
        }
    }
}
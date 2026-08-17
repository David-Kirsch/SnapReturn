package com.davidkirsch.snapreturn.presentation.ui.screens.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.ui.theme.*

@Composable
fun OnboardingScreenTwo(
    onNextClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        containerColor = Color.White,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            // Top Section: Phone & Interactive Receipt Mockup
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(TaskTileBackground),
                contentAlignment = Alignment.BottomCenter
            ) {
                InteractiveReceiptIllustration(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                        .padding(top = 20.dp)
                )
            }

            // Bottom Section: Content & CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .background(Color.White)
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Spacer(modifier = Modifier.height(8.dp))

                    // Main Headline
                    Text(
                        text = "Scan receipts.\nSelect items.",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            color = AccentTeal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 32.sp,
                            lineHeight = 38.sp,
                            textAlign = TextAlign.Center
                        )
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Subtext
                    Text(
                        text = "Snap a photo of any physical or digital receipt. SnapReturn instantly extracts the items. You simply check off the ones you might want to return.",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = TextDark,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center
                        ),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                // CTA Button
                Button(
                    onClick = onNextClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TealBackgroundEnd,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = "Next",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    )
                }
            }
        }
    }
}

/**
 * Pure Compose illustration for the phone bezel, scanned paper receipt, 
 * and interactive floating checkbox item overlays.
 */
@Composable
private fun InteractiveReceiptIllustration(
    modifier: Modifier = Modifier
) {
    // Interactive state so users can tap checkboxes directly in onboarding
    var isNikeSelected by remember { mutableStateOf(true) }
    var isBatteriesSelected by remember { mutableStateOf(false) }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter
    ) {
        // Phone Bezel Container
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .height(340.dp),
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
            color = Color(0xFF1E1E1E), // Dark phone bezel frame
            tonalElevation = 8.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 12.dp, start = 8.dp, end = 8.dp)
                    .background(
                        Color(0xFFF2F4F7),
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                    ),
                contentAlignment = Alignment.TopCenter
            ) {
                // Background Receipt Paper
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .padding(top = 16.dp),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                    color = Color.White,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Store Header
                        Text(
                            text = "Nike Store",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Color.Black
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        // Decorative skeleton line representations
                        Box(
                            modifier = Modifier
                                .width(80.dp)
                                .height(4.dp)
                                .background(Color(0xFFD0D5DD), RoundedCornerShape(2.dp))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(50.dp)
                                .height(4.dp)
                                .background(Color(0xFFE4E7EC), RoundedCornerShape(2.dp))
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Receipt table headers
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Description", fontSize = 11.sp, color = TextMuted)
                            Text("Store", fontSize = 11.sp, color = TextMuted)
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Receipt item lines (faded under overlays)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Nike Running Shoes -", fontSize = 11.sp, color = Color.Gray)
                            Text("$85.00", fontSize = 11.sp, color = Color.Gray)
                        }

                        Spacer(modifier = Modifier.height(65.dp)) // Gap behind floating cards

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                            Text("$97.00", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                        }
                    }
                }

                // Floating Extracted Item Cards Overlay
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 90.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Item 1: Nike Running Shoes
                    ExtractedItemOverlayCard(
                        title = "Nike Running Shoes - $85.00",
                        isSelected = isNikeSelected,
                        onClick = { isNikeSelected = !isNikeSelected }
                    )

                    // Item 2: AA Batteries
                    ExtractedItemOverlayCard(
                        title = "AA Batteries - $12.00",
                        isSelected = isBatteriesSelected,
                        onClick = { isBatteriesSelected = !isBatteriesSelected }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtractedItemOverlayCard(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedBgColor by animateColorAsState(
        targetValue = if (isSelected) CardSurfaceColor else Color.White,
        label = "BgColorAnimation"
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = if (isSelected) TealBackgroundEnd else Color.LightGray,
        label = "BorderColorAnimation"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isSelected) 6.dp else 3.dp,
                shape = RoundedCornerShape(16.dp)
            )
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = animatedBorderColor,
                shape = RoundedCornerShape(16.dp)
            ),
        color = animatedBgColor
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Checkbox Container
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSelected) TealBackgroundEnd else Color.Transparent)
                    .border(
                        width = if (isSelected) 0.dp else 1.5.dp,
                        color = if (isSelected) Color.Transparent else Color.LightGray,
                        shape = RoundedCornerShape(6.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color.Black
                )
            )
        }
    }
}

@Preview(showBackground = true, device = "id:pixel_7")
@Composable
fun OnboardingScreenTwoPreview() {
    OnboardingScreenTwo(onNextClick = {})
}

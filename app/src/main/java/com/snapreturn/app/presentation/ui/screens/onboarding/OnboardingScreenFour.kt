package com.snapreturn.app.presentation.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapreturn.app.ui.theme.*

@Composable
fun OnboardingScreenFour(
    onScanReceiptClick: () -> Unit,
    onUploadFromLibraryClick: () -> Unit,
    onSkipToDashboardClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        containerColor = MintGradientEnd,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(MintGradientStart, MintGradientEnd)
                    )
                )
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Section: Concentric Rings & Camera Icon
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.2f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Spacer(modifier = Modifier.height(24.dp))

                // Concentric Ripple Circles Visual Target
                Box(
                    modifier = Modifier
                        .size(220.dp)
                        .clip(CircleShape)
                        .background(ConcentricRingOuter.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(170.dp)
                            .clip(CircleShape)
                            .background(ConcentricRingMiddle.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center
                    ) {
                        // Core Camera Floating Button
                        Surface(
                            modifier = Modifier.size(116.dp),
                            shape = CircleShape,
                            color = PrimaryEmerald,
                            shadowElevation = 6.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.CameraAlt,
                                    contentDescription = "Camera Icon",
                                    tint = Color.White,
                                    modifier = Modifier.size(52.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Middle Section: Headlines & Value Prop
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.9f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                Text(
                    text = "Let’s secure your\nfirst return",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        color = DeepForestGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 32.sp,
                        lineHeight = 38.sp,
                        textAlign = TextAlign.Center
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Got a recent receipt lying around on your desk or sitting in your photo gallery?\nTry it out right now to see the magic.",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = Color(0xFF222222),
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            // Bottom Section: Actions & Buttons
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Primary CTA: Scan a Receipt
                Button(
                    onClick = onScanReceiptClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryEmerald,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Scan a Receipt",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Secondary CTA: Upload from Photo Library
                OutlinedButton(
                    onClick = onUploadFromLibraryClick,
                    shape = RoundedCornerShape(24.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, DeepForestGreen),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = DeepForestGreen
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            tint = DeepForestGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Upload from Photo Library",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = DeepForestGreen
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Skip Link
                Text(
                    text = "Skip for now (Take me to Dashboard)",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = DeepForestGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSkipToDashboardClick() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Preview(showBackground = true, device = "id:pixel_7")
@Composable
fun OnboardingScreenFourPreview() {
    OnboardingScreenFour(
        onScanReceiptClick = {},
        onUploadFromLibraryClick = {},
        onSkipToDashboardClick = {}
    )
}

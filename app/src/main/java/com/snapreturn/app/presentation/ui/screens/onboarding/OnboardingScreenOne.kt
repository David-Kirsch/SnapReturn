package com.snapreturn.app.presentation.ui.screens.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapreturn.app.R
import com.snapreturn.app.ui.theme.BodyTextGray
import com.snapreturn.app.ui.theme.DeepForestGreen
import com.snapreturn.app.ui.theme.PrimaryEmerald
import com.snapreturn.app.ui.theme.WarmBackground

@Composable
fun OnboardingScreenOne(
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
        ) {
            // Top Section: Illustration Container (Warm Background)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1.2f)
                    .background(WarmBackground),
                contentAlignment = Alignment.BottomCenter
            ) {
                // TODO: Replace with actual ic_onboarding_hook when available
                Image(
                    painter = painterResource(id = R.drawable.onboarding_hook),
                    contentDescription = "Frustrated shopper missing a return deadline",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .padding(top = 24.dp)
                )
            }

            // Bottom Section: Content & CTA (White Surface)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.0f)
                    .background(Color.White)
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Spacer(modifier = Modifier.height(8.dp))

                    // Main Headline
                    Text(
                        text = "Stop throwing\nmoney away.",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            color = DeepForestGreen,
                            fontWeight = FontWeight.Bold,
                            fontSize = 32.sp,
                            lineHeight = 38.sp,
                            textAlign = TextAlign.Center
                        )
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Body Text
                    Text(
                        text = "We’ve all been there—missing a return deadline by just a few days. SnapReturn tracks your receipts so stores never pocket your hard-earned money again.",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = BodyTextGray,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center
                        ),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                // CTA Button
                Button(
                    onClick = onNextClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryEmerald,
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

@Preview(showBackground = true)
@Composable
fun OnboardingScreenOnePreview() {
    OnboardingScreenOne(onNextClick = {})
}

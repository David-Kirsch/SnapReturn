package com.snapreturn.app.presentation.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapreturn.app.R
import com.snapreturn.app.presentation.ui.components.SnapReturnText
import com.snapreturn.app.ui.theme.CardSurfaceColor
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onTimeout: () -> Unit
) {
    var startLogoAnimation by remember { mutableStateOf(false) }
    var startTextAnimation by remember { mutableStateOf(false) }

    // Logo Animation: Scale and Alpha
    val logoScale by animateFloatAsState(
        targetValue = if (startLogoAnimation) 1f else 0.4f,
        animationSpec = tween(durationMillis = 1000, easing = OvershootInterpolator(1.5f).toEasing()),
        label = "LogoScale"
    )
    val logoAlpha by animateFloatAsState(
        targetValue = if (startLogoAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 800),
        label = "LogoAlpha"
    )

    // Text Animation: Slide up and Alpha
    val textAlpha by animateFloatAsState(
        targetValue = if (startTextAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 800, delayMillis = 400),
        label = "TextAlpha"
    )
    val textTranslationY by animateDpAsState(
        targetValue = if (startTextAnimation) 0.dp else 40.dp,
        animationSpec = tween(durationMillis = 1000, delayMillis = 400, easing = EaseOutQuart),
        label = "TextTranslation"
    )

    LaunchedEffect(Unit) {
        startLogoAnimation = true
        startTextAnimation = true
        delay(2500) // Slightly longer to appreciate the sequence
        onTimeout()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CardSurfaceColor),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.shield_logo),
                contentDescription = "SnapReturn Logo",
                modifier = Modifier
                    .size(180.dp)
                    .scale(logoScale)
                    .alpha(logoAlpha)
            )
            
            Spacer(modifier = Modifier.height(28.dp))
            
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, textTranslationY.roundToPx()) }
                    .alpha(textAlpha)
            ) {
                SnapReturnText(addShadow = true)
            }
        }
    }
}

// Helpers for smooth interpolators
private fun OvershootInterpolator(tension: Float = 2f): android.view.animation.OvershootInterpolator =
    android.view.animation.OvershootInterpolator(tension)

private fun android.view.animation.Interpolator.toEasing() = Easing { x ->
    getInterpolation(x)
}

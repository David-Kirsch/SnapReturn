package com.snapreturn.app.presentation.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.snapreturn.app.R
import com.snapreturn.app.presentation.ui.components.SnapReturnText
import com.snapreturn.app.ui.theme.DarkTeal
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onTimeout: () -> Unit
) {
    var startAnimation by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0.8f,
        animationSpec = tween(durationMillis = 800, easing = OvershootInterpolator(2f).toEasing()),
        label = "LogoScale"
    )

    LaunchedEffect(Unit) {
        startAnimation = true
        delay(2000) // Show splash for 2 seconds
        onTimeout()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkTeal),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.inverse_shield),
                contentDescription = "SnapReturn Logo",
                modifier = Modifier
                    .size(180.dp)
                    .scale(scale)
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            SnapReturnText(isDark = true)
        }
    }
}

// Helper to convert OvershootInterpolator to Easing
private fun OvershootInterpolator(tension: Float = 2f): android.view.animation.OvershootInterpolator =
    android.view.animation.OvershootInterpolator(tension)

private fun android.view.animation.Interpolator.toEasing() = Easing { x ->
    getInterpolation(x)
}

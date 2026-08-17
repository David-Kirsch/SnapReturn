package com.davidkirsch.snapreturn.presentation.ui.utils

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Stainless Steel Color Palette (Muted for a subtle brushed look)
val SteelLightHighlight = Color(0xFFECEEF0)
val SteelBaseLight = Color(0xFFDCDDE0)
val SteelMidGrey = Color(0xFFA8A9AD)
val SteelDarkShadow = Color(0xFF6E7074)
val SteelBorder = Color(0xFF888A8E)

/**
 * Applies a stainless steel effect with multi-stop gradients and specular highlights.
 */
fun Modifier.stainlessSteel(
    shape: Shape = RoundedCornerShape(12.dp),
    borderWidth: Dp = 1.dp
): Modifier = this
    // 1. Base Multi-Stop Metallic Gradient
    .background(
        brush = Brush.linearGradient(
            0.0f to SteelBaseLight,
            0.2f to SteelLightHighlight,
            0.45f to SteelMidGrey,
            0.50f to SteelLightHighlight,
            0.55f to SteelDarkShadow,
            0.80f to SteelBaseLight,
            1.0f to SteelMidGrey,
            start = Offset(0f, 0f),
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        ),
        shape = shape
    )
    // 2. Outer Metallic Edge Border
    .border(
        width = borderWidth,
        color = SteelBorder.copy(alpha = 0.7f),
        shape = shape
    )
    // 3. Top Specular Edge Highlight & Bottom Bevel Shadow
    .drawWithContent {
        drawContent() // Draw the child content first
        
        // Crisp Top Specular Highlight (Subtle 1dp line inside edge)
        drawLine(
            color = Color.White.copy(alpha = 0.4f),
            start = Offset(x = 12.dp.toPx(), y = 1.dp.toPx()),
            end = Offset(x = size.width - 12.dp.toPx(), y = 1.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )
        
        // Bottom Inner Bevel Shadow (Subtle 1dp line inside edge)
        drawLine(
            color = Color.Black.copy(alpha = 0.2f),
            start = Offset(x = 12.dp.toPx(), y = size.height - 1.dp.toPx()),
            end = Offset(x = size.width - 12.dp.toPx(), y = size.height - 1.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )
    }

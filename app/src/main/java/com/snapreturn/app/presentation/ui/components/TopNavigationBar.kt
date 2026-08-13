package com.snapreturn.app.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapreturn.app.ui.theme.TealBackgroundEnd

val BrushedMetalGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFF8FAFB), // Clean white-smoke top
        Color(0xFFE2E8F0), // Soft slate middle
        Color(0xFFCBD5E1)  // Refined cool gray bottom
    )
)

@Composable
fun SnapReturnText(modifier: Modifier = Modifier) {
    val annotatedString = buildAnnotatedString {
        withStyle(style = SpanStyle(color = Color(0xFF1E2022))) {
            append("Snap")
        }
        withStyle(style = SpanStyle(color = TealBackgroundEnd)) {
            append("Return")
        }
    }

    Text(
        text = annotatedString,
        fontSize = 28.sp, // Slightly adjusted for navigation bar scale
        fontWeight = FontWeight.ExtraBold,
        modifier = modifier
    )
}

@Composable
fun TopNavigationBar(
    onBackClick: (() -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shadowElevation = 2.dp,
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush = BrushedMetalGradient)
                .drawBehind {
                    // Thin bottom border for high-end definition
                    drawLine(
                        color = Color.Black.copy(alpha = 0.08f),
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            // Centered Branding
            SnapReturnText()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp), // Height increased slightly for branding presence
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left side: Back Button
                Box(modifier = Modifier.size(32.dp)) {
                    if (onBackClick != null) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFF1E2022),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Right side: Actions
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (trailingAction != null) {
                        trailingAction()
                    }

                    if (onSearchClick != null) {
                        IconButton(
                            onClick = onSearchClick,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                modifier = Modifier.size(20.dp),
                                tint = Color(0xFF5A6065)
                            )
                        }
                    }
                }
            }
        }
    }
}

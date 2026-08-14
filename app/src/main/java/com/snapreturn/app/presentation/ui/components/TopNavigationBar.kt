package com.snapreturn.app.presentation.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapreturn.app.ui.theme.DarkTeal
import com.snapreturn.app.ui.theme.TealBackgroundEnd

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
    onSearchClick: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding(), // Move padding to the root Surface of the top bar
        color = Color.Transparent,
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(64.dp), // Fixed height to prevent layout jumps
            contentAlignment = Alignment.CenterStart
        ) {
            SnapReturnText()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Ensure the icons area has a consistent minimum width if needed, 
                // but centering branding on the left and icons on the right 
                // should be stable with fixed height Box.
                if (trailingAction != null) {
                    trailingAction()
                    Spacer(modifier = Modifier.width(8.dp))
                }
                if (onSearchClick != null) {
                    IconButton(
                        onClick = onSearchClick,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = DarkTeal
                        )
                    }
                }
            }
        }
    }
}

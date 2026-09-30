package com.davidkirsch.snapreturn.presentation.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.davidkirsch.snapreturn.ui.theme.AppTextStyles
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SnapReturnText(
    modifier: Modifier = Modifier,
    addShadow: Boolean = false,
    // Callers on a dark/colored background (e.g. a teal gradient promo) can override these
    // for contrast; defaults match the normal top-bar-on-light-surface treatment exactly.
    snapColor: Color = MaterialTheme.colorScheme.onSurface,
    returnColor: Color = MaterialTheme.colorScheme.primary,
    // Default (Start) matches Text's own default, so every existing call site (the actual
    // top bar) is unaffected; a caller centering this within a fillMaxWidth() modifier (e.g.
    // a promo bottom sheet) can override it.
    textAlign: TextAlign = TextAlign.Start
) {
    val annotatedString = buildAnnotatedString {
        withStyle(style = SpanStyle(color = snapColor)) {
            append("Snap")
        }
        withStyle(style = SpanStyle(color = returnColor)) {
            append("Return")
        }
    }

    Text(
        text = annotatedString,
        fontSize = if (addShadow) 32.sp else 24.sp, // Slightly adjusted for navigation bar scale
        fontWeight = FontWeight.ExtraBold,
        style = TextStyle(
            shadow = if (addShadow) Shadow(
                color = Color.Black.copy(alpha = 0.5f),
                offset = Offset(2f, 2f),
                blurRadius = 4f
            ) else null
        ),
        textAlign = textAlign,
        modifier = modifier
    )
}

@Composable
fun TopNavigationBar(
    title: String? = null,
    onSearchClick: (() -> Unit)? = null,
    onBackClick: (() -> Unit)? = null,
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
                .padding(horizontal = if (onBackClick != null) 8.dp else 20.dp)
                .height(64.dp), // Fixed height to prevent layout jumps
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxHeight()
            ) {
                if (onBackClick != null) {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                if (title == null) {
                    SnapReturnText()
                } else {
                    Text(
                        text = title,
                        style = AppTextStyles.ScreenHeader,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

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
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

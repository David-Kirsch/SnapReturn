package com.snapreturn.app.presentation.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
    onBackClick: (() -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            SnapReturnText()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(32.dp)) {
                    if (onBackClick != null) {
                        IconButton(onClick = onBackClick, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = DarkTeal
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (trailingAction != null) {
                        trailingAction()
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    if (onSearchClick != null) {
                        IconButton(onClick = onSearchClick) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = DarkTeal
                            )
                        }
                    } else {
                        // Spacer to keep layout balanced if no search or trailing action
                        Spacer(modifier = Modifier.width(32.dp))
                    }
                }
            }
        }
    }
}

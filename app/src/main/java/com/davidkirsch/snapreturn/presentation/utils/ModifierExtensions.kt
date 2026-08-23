package com.davidkirsch.snapreturn.presentation.utils

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Adds fading edges to a horizontal scrollable container to indicate more content is available.
 */
fun Modifier.horizontalFadingEdges(
    state: LazyListState,
    fadeWidth: Dp = 24.dp,
    edgeColor: Color = Color(0xFFF9FAFB) // LightCanvas color
): Modifier = this.drawWithContent {
    drawContent()
    
    val canScrollBackward = state.canScrollBackward
    val canScrollForward = state.canScrollForward
    
    if (canScrollBackward) {
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(edgeColor, Color.Transparent),
                startX = 0f,
                endX = fadeWidth.toPx()
            ),
            size = Size(fadeWidth.toPx(), size.height)
        )
    }
    
    if (canScrollForward) {
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, edgeColor),
                startX = size.width - fadeWidth.toPx(),
                endX = size.width
            ),
            topLeft = Offset(size.width - fadeWidth.toPx(), 0f),
            size = Size(fadeWidth.toPx(), size.height)
        )
    }
}

/**
 * Adds a thin, subtle horizontal scrollbar at the bottom of the container.
 */
fun Modifier.horizontalScrollbar(
    state: LazyListState,
    color: Color = Color.Black.copy(alpha = 0.1f),
    thickness: Dp = 2.dp,
    bottomPadding: Dp = 0.dp
): Modifier = this.drawWithContent {
    drawContent()
    
    val layoutInfo = state.layoutInfo
    val visibleItemsInfo = layoutInfo.visibleItemsInfo
    if (visibleItemsInfo.isEmpty()) return@drawWithContent
    
    val totalItemsCount = layoutInfo.totalItemsCount
    val visibleItemsCount = visibleItemsInfo.size
    
    // Only show if we can actually scroll
    if (visibleItemsCount >= totalItemsCount && state.firstVisibleItemScrollOffset == 0) return@drawWithContent
    
    val viewportWidth = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
    if (viewportWidth <= 0) return@drawWithContent
    
    // Estimate total content width
    // For simplicity, we use the average item width if they vary
    val avgItemWidth = visibleItemsInfo.map { it.size }.average().toFloat()
    val totalContentWidth = avgItemWidth * totalItemsCount
    
    if (totalContentWidth <= viewportWidth) return@drawWithContent
    
    val scrollbarWidth = size.width
    val thumbWidth = (viewportWidth / totalContentWidth) * scrollbarWidth
    
    // Calculate current scroll position
    val firstVisibleIndex = state.firstVisibleItemIndex
    val firstVisibleOffset = state.firstVisibleItemScrollOffset
    val currentScroll = (firstVisibleIndex * avgItemWidth) + firstVisibleOffset
    val scrollRatio = currentScroll / (totalContentWidth - viewportWidth)
    
    val thumbOffset = scrollRatio * (scrollbarWidth - thumbWidth)
    
    drawRect(
        color = color,
        topLeft = Offset(
            x = thumbOffset.coerceIn(0f, scrollbarWidth - thumbWidth),
            y = size.height - thickness.toPx() - bottomPadding.toPx()
        ),
        size = Size(thumbWidth.coerceIn(20.dp.toPx(), scrollbarWidth), thickness.toPx())
    )
}

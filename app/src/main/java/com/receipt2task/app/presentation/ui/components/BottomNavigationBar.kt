package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Grid3x3
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receipt2task.app.R
import com.receipt2task.app.presentation.ui.screens.NavigationItem

// Fixed Bezier Cradle Shape to prevent oval distortion
class FixedCradleShape(
    private val cutoutWidthDp: Dp = 84.dp,
    private val cutoutDepthDp: Dp = 32.dp
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path().apply {
            reset()
            val centerX = size.width / 2f
            val widthPx = with(density) { cutoutWidthDp.toPx() }
            val depthPx = with(density) { cutoutDepthDp.toPx() }
            val halfW = widthPx / 2f

            // Top-left start
            moveTo(0f, 0f)
            lineTo(centerX - halfW, 0f)

            // Left shoulder down to trough
            cubicTo(
                centerX - (halfW * 0.5f), 0f,
                centerX - (halfW * 0.5f), depthPx,
                centerX, depthPx
            )

            // Right trough up to shoulder
            cubicTo(
                centerX + (halfW * 0.5f), depthPx,
                centerX + (halfW * 0.5f), 0f,
                centerX + halfW, 0f
            )

            // Top-right end
            lineTo(size.width, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

val MetallicNavGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFFFFFFF),
        Color(0xFFE5E8ED),
        Color(0xFFBCC1CA)
    )
)

@Composable
fun BottomNavigationBar(
    selectedItem: NavigationItem? = null,
    onNavigationItemClick: (NavigationItem) -> Unit = {}
) {
    val navigationItems = listOf(
        NavigationItem("home", "Home", Icons.Default.Home, "Home"),
        NavigationItem("scan", "Scan", Icons.Filled.DocumentScanner, "Scan"),
        NavigationItem("categories", "Categories", Icons.Filled.Category, "Categories"),
        NavigationItem("settings", "Settings", Icons.Default.Settings, "Settings")
    )

    // Expanded cradle width (from 82.dp -> 96.dp) to accommodate the larger button
    val cradleShape = FixedCradleShape(
        cutoutWidthDp = 130.dp,
        cutoutDepthDp = 50.dp
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .background(Color.Transparent)
    ) {
        // Cradled Dock Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = cradleShape,
                    ambientColor = Color.Black.copy(alpha = 0.6f),
                    spotColor = Color.Black.copy(alpha = 0.7f)
                )
                .background(brush = MetallicNavGradient, shape = cradleShape)
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.9f),
                    shape = cradleShape
                )
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(top = 10.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavItem(navigationItems[0], selectedItem?.id == "home") {
                    onNavigationItemClick(navigationItems[0])
                }
                BottomNavItem(navigationItems[1], selectedItem?.id == "scan") {
                    onNavigationItemClick(navigationItems[1])
                }

                // Expanded middle spacer (from 84.dp -> 98.dp)
                Spacer(modifier = Modifier.width(98.dp))

                BottomNavItem(navigationItems[2], selectedItem?.id == "categories") {
                    onNavigationItemClick(navigationItems[2])
                }
                BottomNavItem(navigationItems[3], selectedItem?.id == "settings") {
                    onNavigationItemClick(navigationItems[3])
                }
            }
        }

        // Larger Center Icon Badge (66.dp container with 50.dp icon)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = 2.dp)
                .size(80.dp) // <-- Increased size here
                .shadow(
                    elevation = 12.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.5f),
                    spotColor = Color.Black.copy(alpha = 0.6f)
                )
                .background(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF8A909A), Color(0xFF3F444D))
                    ),
                    shape = CircleShape
                )
                .padding(2.dp)
                .background(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFC0C5D0))
                    ),
                    shape = CircleShape
                )
                .border(1.dp, Color.White, CircleShape)
                .clickable { onNavigationItemClick(navigationItems[1]) },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.icon),
                contentDescription = "Main App Icon",
                modifier = Modifier.size(55.dp) // <-- Scaled up image asset
            )
        }
    }
}

@Composable
fun RowScope.BottomNavItem(
    item: NavigationItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = item.contentDescription,
            modifier = Modifier.size(24.dp),
            tint = Color(0xFF0F1115)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = item.label,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = Color(0xFF0F1115)
        )
    }
}
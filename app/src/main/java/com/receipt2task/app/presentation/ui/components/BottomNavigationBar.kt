package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
    // Defined distinct NavigationItem destinations including Tasks for the central badge
    val homeItem = NavigationItem("home", "Home", Icons.Default.Home, "Home")
    val scanItem = NavigationItem("scan", "Scan", Icons.Filled.DocumentScanner, "Scan")
    val tasksItem = NavigationItem("tasks", "Tasks", Icons.Default.ListAlt, "Tasks")
    val categoriesItem = NavigationItem("categories", "Categories", Icons.Filled.Category, "Categories")
    val settingsItem = NavigationItem("settings", "Settings", Icons.Default.Settings, "Settings")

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
                BottomNavItem(homeItem, selectedItem?.id == "home") {
                    onNavigationItemClick(homeItem)
                }
                BottomNavItem(scanItem, selectedItem?.id == "scan") {
                    onNavigationItemClick(scanItem)
                }

                // Middle spacer for cradle notch
                Spacer(modifier = Modifier.width(98.dp))

                BottomNavItem(categoriesItem, selectedItem?.id == "categories") {
                    onNavigationItemClick(categoriesItem)
                }
                BottomNavItem(settingsItem, selectedItem?.id == "settings") {
                    onNavigationItemClick(settingsItem)
                }
            }
        }

        // Center Icon Badge routing directly to the Tasks screen
        val isTasksSelected = selectedItem?.id == "tasks"
        val activeColor = Color(0xFF287983)

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = 2.dp)
                .size(80.dp)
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
                .then(
                    if (isTasksSelected) {
                        Modifier.background(activeColor, CircleShape)
                    } else {
                        Modifier.background(
                            Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFC0C5D0))),
                            CircleShape
                        )
                    }
                )
                .border(
                    width = 2.dp,
                    color = if (isTasksSelected) activeColor else Color.White,
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onNavigationItemClick(tasksItem) },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.icon),
                contentDescription = "Tasks",
                modifier = Modifier.size(55.dp)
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
    val activeColor = Color(0xFF287983)
    val inactiveColor = Color(0xFF0F1115)
    
    Column(
        modifier = Modifier
            .weight(1f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = item.contentDescription,
            modifier = Modifier.size(24.dp),
            tint = if (isSelected) activeColor else inactiveColor
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = item.label,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (isSelected) activeColor else inactiveColor
        )
        
        // Active Indicator Dot
        if (isSelected) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(4.dp)
                    .background(activeColor, CircleShape)
            )
        } else {
            // Spacer to keep layout height consistent
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
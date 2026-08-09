package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.extended.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receipt2task.app.presentation.ui.screens.NavigationItem

@Composable
fun BottomNavigationBar(
    selectedItem: NavigationItem? = null,
    onNavigationItemClick: (NavigationItem) -> Unit = {}
) {
    val navigationItems = listOf(
        NavigationItem(
            id = "home",
            label = "Home",
            icon = Icons.Default.Home,
            contentDescription = "Home"
        ),
        NavigationItem(
            id = "scan",
            label = "Scan",
            icon = Icons.Outlined.Receipt,
            contentDescription = "Scan Receipt"
        ),
        NavigationItem(
            id = "categories",
            label = "Categories",
            icon = Icons.Outlined.Category,
            contentDescription = "Categories"
        ),
        NavigationItem(
            id = "settings",
            label = "Settings",
            icon = Icons.Default.Settings,
            contentDescription = "Settings"
        )
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .background(
                color = Color(0xFFC0C5D0),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            )
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            )
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Home
            BottomNavItem(
                item = navigationItems[0],
                isSelected = selectedItem?.id == navigationItems[0].id,
                onClick = { onNavigationItemClick(navigationItems[0]) },
                isFab = false
            )

            // Scan
            BottomNavItem(
                item = navigationItems[1],
                isSelected = selectedItem?.id == navigationItems[1].id,
                onClick = { onNavigationItemClick(navigationItems[1]) },
                isFab = false
            )

            // FAB Center Camera Icon
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(
                        color = Color(0xFF666666),
                        shape = CircleShape
                    )
                    .shadow(elevation = 8.dp, shape = CircleShape)
                    .clickable { onNavigationItemClick(navigationItems[1]) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Receipt,
                    contentDescription = "Scan Receipt",
                    modifier = Modifier.size(32.dp),
                    tint = Color.White
                )
            }

            // Categories
            BottomNavItem(
                item = navigationItems[2],
                isSelected = selectedItem?.id == navigationItems[2].id,
                onClick = { onNavigationItemClick(navigationItems[2]) },
                isFab = false
            )

            // Settings
            BottomNavItem(
                item = navigationItems[3],
                isSelected = selectedItem?.id == navigationItems[3].id,
                onClick = { onNavigationItemClick(navigationItems[3]) },
                isFab = false
            )
        }
    }
}

@Composable
fun RowScope.BottomNavItem(
    item: NavigationItem,
    isSelected: Boolean = false,
    onClick: () -> Unit = {},
    isFab: Boolean = false
) {
    if (isFab) return

    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .weight(1f)
            .height(60.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = item.contentDescription,
            modifier = Modifier.size(28.dp),
            tint = Color(0xFF333333)
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = item.label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal,
            color = Color(0xFF333333)
        )
    }
}

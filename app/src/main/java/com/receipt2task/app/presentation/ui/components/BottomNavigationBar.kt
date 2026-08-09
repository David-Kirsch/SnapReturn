package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
            icon = Icons.Default.List,
            contentDescription = "Scan Receipt"
        ),
        NavigationItem(
            id = "categories",
            label = "Categories",
            icon = Icons.Default.Settings,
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
                color = Color(0xFFF5F5F5),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
            )
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
            )
            .padding(vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            navigationItems.forEach { item ->
                BottomNavItem(
                    item = item,
                    isSelected = selectedItem?.id == item.id,
                    onClick = { onNavigationItemClick(item) }
                )
            }
        }
    }
}

@Composable
fun RowScope.BottomNavItem(
    item: NavigationItem,
    isSelected: Boolean = false,
    onClick: () -> Unit = {}
) {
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
            tint = if (isSelected) Color(0xFFFF6B35) else Color(0xFF999999)
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = item.label,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = if (isSelected) Color(0xFFFF6B35) else Color(0xFF999999)
        )

        if (isSelected) {
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .width(32.dp)
                    .height(3.dp)
                    .background(
                        color = Color(0xFFFF6B35),
                        shape = RoundedCornerShape(1.5.dp)
                    )
            )
        }
    }
}

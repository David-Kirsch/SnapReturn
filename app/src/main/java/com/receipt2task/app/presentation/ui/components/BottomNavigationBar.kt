package com.receipt2task.app.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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
        NavigationItem("home", "Home", Icons.Default.Home, "Home"),
        NavigationItem("scan", "Scan", Icons.Outlined.Receipt, "Scan"),
        NavigationItem("categories", "Categories", Icons.Outlined.Category, "Categories"),
        NavigationItem("settings", "Settings", Icons.Default.Settings, "Settings")
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .shadow(20.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(Color(0xFFE2E5EB), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .padding(vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Navigation Tabs
            BottomNavItem(navigationItems[0], selectedItem?.id == "home") { onNavigationItemClick(navigationItems[0]) }
            BottomNavItem(navigationItems[1], selectedItem?.id == "scan") { onNavigationItemClick(navigationItems[1]) }

            // Elevated Action Button
            Box(
                modifier = Modifier
                    .offset(y = (-16).dp)
                    .size(56.dp)
                    .shadow(10.dp, CircleShape)
                    .background(Color(0xFF555D68), CircleShape)
                    .clickable { onNavigationItemClick(navigationItems[1]) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = "Scan",
                    modifier = Modifier.size(28.dp),
                    tint = Color.White
                )
            }

            BottomNavItem(navigationItems[2], selectedItem?.id == "categories") { onNavigationItemClick(navigationItems[2]) }
            BottomNavItem(navigationItems[3], selectedItem?.id == "settings") { onNavigationItemClick(navigationItems[3]) }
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
            tint = if (isSelected) Color(0xFF1E2022) else Color(0xFF757D8A)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = item.label,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) Color(0xFF1E2022) else Color(0xFF757D8A)
        )
    }
}
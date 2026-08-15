package com.snapreturn.app.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapreturn.app.data.model.StorePolicy
import com.snapreturn.app.presentation.ui.viewmodel.StorePoliciesViewModel
import com.snapreturn.app.ui.theme.*

@Composable
fun StorePoliciesScreen(
    viewModel: StorePoliciesViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    onScanReceiptForStore: (String) -> Unit
) {
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val policies by viewModel.filteredPolicies.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightCanvas)
            .padding(horizontal = 20.dp)
    ) {
        // Header
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Store Policies",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = DarkTeal
        )
        Text(
            text = "Instant return windows & rules before you buy",
            fontSize = 14.sp,
            color = TextMutedGrey,
            modifier = Modifier.padding(top = 4.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { viewModel.onSearchQueryChanged(it) },
            placeholder = { Text("Search stores...", color = TextMutedGrey) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null, tint = DarkTeal) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                        Icon(Icons.Default.Close, null, tint = TextMutedGrey)
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = DarkTeal,
                unfocusedBorderColor = Color(0xFFE5E7EB),
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Filter Chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            items(viewModel.categories) { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { viewModel.onCategorySelected(category) },
                    label = { Text(category) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DarkTeal,
                        selectedLabelColor = Color.White,
                        containerColor = Color.White,
                        labelColor = TextMutedGrey
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        borderColor = if (selectedCategory == category) DarkTeal else Color(0xFFE5E7EB),
                        enabled = true,
                        selected = selectedCategory == category,
                        borderWidth = 1.dp
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Policies List
        if (policies.isEmpty()) {
            EmptySearchState(onScanClick = { onScanReceiptForStore("") })
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(policies) { policy ->
                    PolicyCard(
                        policy = policy,
                        onScanClick = { onScanReceiptForStore(policy.storeName) }
                    )
                }
            }
        }
    }
}

@Composable
fun PolicyCard(
    policy: StorePolicy,
    onScanClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE5E7EB))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = policy.storeName,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDarkGrey
                    )
                    Text(
                        text = policy.category,
                        fontSize = 12.sp,
                        color = TextMutedGrey
                    )
                }
                
                // Return Window Badge
                Surface(
                    color = DarkTeal,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = policy.windowDisplay,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Restocking Fee Alert
            policy.restockingFeeAlert?.let { alert ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFEF3C7), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color(0xFF92400E),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = alert,
                        fontSize = 12.sp,
                        color = Color(0xFF92400E),
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Key Rules
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RuleItem(text = if (policy.receiptRequired) "Receipt Required" else "No Receipt Needed")
                if (policy.freeReturnShipping) {
                    RuleItem(text = "Free Return Shipping")
                }
                policy.keyRules.take(2).forEach { rule ->
                    RuleItem(text = rule)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // CTA Button
            TextButton(
                onClick = onScanClick,
                modifier = Modifier.align(Alignment.End),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(
                    Icons.Default.PhotoCamera,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = DarkTeal
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Scan ${policy.storeName} Receipt",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = DarkTeal
                )
            }
        }
    }
}

@Composable
fun RuleItem(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            Icons.Default.Check,
            contentDescription = null,
            tint = PrimaryEmerald,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            fontSize = 13.sp,
            color = TextDarkGrey
        )
    }
}

@Composable
fun EmptySearchState(onScanClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE5E7EB))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(MintAccent.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.SearchOff,
                    contentDescription = null,
                    tint = DarkTeal,
                    modifier = Modifier.size(32.dp)
                )
            }
            
            Text(
                text = "Store not listed?",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextDarkGrey
            )
            
            Text(
                text = "Snap a receipt and AI will extract the policy for you automatically.",
                fontSize = 14.sp,
                color = TextMutedGrey,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
            
            Button(
                onClick = onScanClick,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DarkTeal)
            ) {
                Icon(Icons.Default.PhotoCamera, null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan Receipt", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewPolicyCard() {
    SnapReturnTheme {
        Box(modifier = Modifier.background(LightCanvas).padding(20.dp)) {
            PolicyCard(
                policy = StorePolicy(
                    id = "apple",
                    storeName = "Apple",
                    category = "Electronics",
                    returnWindowDays = 14,
                    windowDisplay = "14 Days",
                    receiptRequired = true,
                    restockingFeeAlert = null,
                    freeReturnShipping = true,
                    keyRules = listOf("Original packaging required", "Opened software non-refundable"),
                    holidayExtensionNote = null
                ),
                onScanClick = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewPolicyCardWithAlert() {
    SnapReturnTheme {
        Box(modifier = Modifier.background(LightCanvas).padding(20.dp)) {
            PolicyCard(
                policy = StorePolicy(
                    id = "bestbuy",
                    storeName = "Best Buy",
                    category = "Electronics",
                    returnWindowDays = 15,
                    windowDisplay = "15 Days",
                    receiptRequired = true,
                    restockingFeeAlert = "15% restocking fee on opened items",
                    freeReturnShipping = false,
                    keyRules = listOf("Must be in like-new condition"),
                    holidayExtensionNote = null
                ),
                onScanClick = {}
            )
        }
    }
}

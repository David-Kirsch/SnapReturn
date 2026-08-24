package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.data.model.StorePolicy
import com.davidkirsch.snapreturn.presentation.ui.components.PaywallBottomSheet
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.StorePoliciesViewModel
import com.davidkirsch.snapreturn.presentation.utils.horizontalFadingEdges
import com.davidkirsch.snapreturn.presentation.utils.horizontalScrollbar
import com.davidkirsch.snapreturn.ui.theme.*
import com.davidkirsch.snapreturn.R

@Composable
fun StorePoliciesScreen(
    viewModel: StorePoliciesViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    billingViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    onScanReceiptForStore: (String) -> Unit
) {
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val policies by viewModel.filteredPolicies.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val isSubscribed by billingViewModel.billingRepository.isSubscribed.collectAsState()
    
    var showPaywall by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightCanvas)
            .padding(horizontal = 20.dp)
    ) {
        // Header
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Instant return windows & rules",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextDarkGrey,
            )
            
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = DarkTeal
                    )
                } else {
                    IconButton(
                        onClick = { viewModel.refreshPolicies() },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Policies",
                            tint = DarkTeal,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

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
        val categoryScrollState = rememberLazyListState()
        LazyRow(
            state = categoryScrollState,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
            modifier = Modifier
                .horizontalFadingEdges(categoryScrollState, edgeColor = LightCanvas)
                .horizontalScrollbar(categoryScrollState, bottomPadding = 4.dp)
        ) {
            items(categories) { category ->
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
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                items(policies) { policy ->
                    PolicyCard(
                        policy = policy,
                        isSubscribed = isSubscribed,
                        onScanClick = { onScanReceiptForStore(policy.storeName) },
                        onLockedClick = { 
                            viewModel.analyticsManager.logLockedPolicyTapped(policy.storeName)
                            showPaywall = true 
                        }
                    )
                }
            }
        }

        if (showPaywall) {
            val context = LocalContext.current
            PaywallBottomSheet(
                onDismiss = { showPaywall = false },
                billingRepository = billingViewModel.billingRepository,
                activity = context as android.app.Activity
            )
        }
        Spacer(modifier = Modifier.height(80.dp))
    }
}

@Composable
fun PolicyCard(
    policy: StorePolicy,
    isSubscribed: Boolean,
    onScanClick: () -> Unit,
    onLockedClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isSubscribed) { onLockedClick() },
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
                    color = if (isSubscribed) DarkTeal else Color.LightGray.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (isSubscribed) policy.windowDisplay else "Locked",
                        color = if (isSubscribed) Color.White else TextMutedGrey,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .blur(if (isSubscribed) 0.dp else 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box {
                Column(
                    modifier = Modifier
                        .blur(if (isSubscribed) 0.dp else 12.dp)
                ) {
                    // Restocking Fee Alert
                    if (policy.restockingFeeAlert != null || !isSubscribed) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSubscribed) Color(0xFFFEF3C7) else Color.LightGray.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (isSubscribed) Color(0xFF92400E) else Color.Gray.copy(alpha = 0.5f),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isSubscribed) policy.restockingFeeAlert ?: "" else "Restocking fee info locked",
                                fontSize = 12.sp,
                                color = if (isSubscribed) Color(0xFF92400E) else Color.Gray.copy(alpha = 0.5f),
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Key Rules
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isSubscribed) {
                            RuleItem(text = if (policy.receiptRequired) "Receipt Required" else "No Receipt Needed")
                            if (policy.freeReturnShipping) {
                                RuleItem(text = "Free Return Shipping")
                            }
                            policy.keyRules.forEach { rule ->
                                RuleItem(text = rule)
                            }
                        } else {
                            RuleItem(text = "Return requirements locked", isLocked = true)
                            RuleItem(text = "Shipping policy locked", isLocked = true)
                        }
                    }

                    // Holiday Extension Note
                    if (isSubscribed && !policy.holidayExtensionNote.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            color = Color(0xFFF3F4F6),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Event,
                                    contentDescription = null,
                                    tint = Color(0xFF4B5563),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = policy.holidayExtensionNote,
                                    fontSize = 12.sp,
                                    color = Color(0xFF4B5563),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (!isSubscribed) {
                    Surface(
                        onClick = onLockedClick,
                        color = Color.Transparent,
                        modifier = Modifier.matchParentSize()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = DarkTeal,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Premium Feature",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkTeal
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // CTA Button
            TextButton(
                onClick = if (isSubscribed) onScanClick else onLockedClick,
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
fun RuleItem(text: String, isLocked: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.Check,
            contentDescription = null,
            tint = if (isLocked) Color.Gray.copy(alpha = 0.5f) else PrimaryEmerald,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            fontSize = 13.sp,
            color = if (isLocked) Color.Gray.copy(alpha = 0.5f) else TextDarkGrey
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
                isSubscribed = true,
                onScanClick = {},
                onLockedClick = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewPolicyCardLocked() {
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
                isSubscribed = false,
                onScanClick = {},
                onLockedClick = {}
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
                isSubscribed = true,
                onScanClick = {},
                onLockedClick = {}
            )
        }
    }
}

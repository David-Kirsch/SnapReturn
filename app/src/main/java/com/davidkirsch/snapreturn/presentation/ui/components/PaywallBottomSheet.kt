package com.davidkirsch.snapreturn.presentation.ui.components

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.ProductDetails
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.domain.model.SubscriptionTier
import com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallBottomSheet(
    onDismiss: () -> Unit,
    billingRepository: BillingRepository,
    activity: Activity,
    analyticsManager: AnalyticsManager = hiltViewModel<com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel>().analyticsManager,
    currentTier: SubscriptionTier = SubscriptionTier.FREE,
    emptyStateViewModel: com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmptyStateViewModel = hiltViewModel()
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val products by billingRepository.products.collectAsState()
    val subscriptionProducts = remember(products) {
        products.filter { it.productType == BillingClient.ProductType.SUBS }
    }
    val maxActiveItemsLimit by emptyStateViewModel.maxActiveItemsLimit.collectAsState()
    val maxSubscribedItems = remember(maxActiveItemsLimit) {
        emptyStateViewModel.preferenceManager.getMaxActiveItems(isSubscribed = true)
    }
    
    // Track Paywall Impression & ensure billing connection is active
    LaunchedEffect(Unit) {
        billingRepository.startConnection()
        analyticsManager.logPaywallOpened(currentTier.name)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        PaywallContent(
            products = subscriptionProducts,
            currentTier = currentTier,
            onProductSelected = { 
                analyticsManager.logSubscriptionOptionClicked(it.productId)
                billingRepository.launchBillingFlow(activity, it)
                onDismiss()
            },
            onDismiss = onDismiss,
            maxActiveItems = maxSubscribedItems
        )
    }
}

@Composable
fun PaywallContent(
    products: List<ProductDetails>,
    currentTier: SubscriptionTier,
    onProductSelected: (ProductDetails) -> Unit,
    onDismiss: () -> Unit,
    maxActiveItems: Int = 10
) {
    var isLoading by remember { mutableStateOf(products.isEmpty()) }

    LaunchedEffect(products) {
        if (products.isNotEmpty()) {
            isLoading = false
        } else {
            // Allow up to 2 seconds for Google Play to return product details before falling back
            kotlinx.coroutines.delay(2000)
            if (products.isEmpty()) {
                isLoading = false
            }
        }
    }

    val isDemoMode = !isLoading && products.isEmpty()
    val scrollState = rememberScrollState()
    
    var selectedTier by remember { mutableStateOf(SubscriptionTier.PRO) }
    var selectedProductId by remember { mutableStateOf<String?>(null) }
    
    val filteredProducts = remember(products, selectedTier) {
        if (isDemoMode) products else {
            products.filter { it.productId.contains(selectedTier.name.lowercase()) }
        }
    }

    // Auto-select yearly for the selected tier
    LaunchedEffect(filteredProducts, selectedTier) {
        selectedProductId = if (isDemoMode) {
            if (selectedTier == SubscriptionTier.PRO) "pro_annual" else "premium_annual"
        } else {
            filteredProducts.find { it.productId.contains("annual") }?.productId 
                ?: filteredProducts.firstOrNull()?.productId
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }

        Text(
            text = if (selectedTier == SubscriptionTier.PRO) "Unlock SnapReturn Pro" else "Get SnapReturn Premium",
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(16.dp))

        // Tier Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(4.dp)
        ) {
            TierOption(
                label = "Premium",
                isSelected = selectedTier == SubscriptionTier.PREMIUM,
                modifier = Modifier.weight(1f),
                onClick = { selectedTier = SubscriptionTier.PREMIUM }
            )
            TierOption(
                label = "Pro",
                isSelected = selectedTier == SubscriptionTier.PRO,
                modifier = Modifier.weight(1f),
                onClick = { selectedTier = SubscriptionTier.PRO }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        
        Text(
            text = if (selectedTier == SubscriptionTier.PRO) 
                "The ultimate toolkit for smart shoppers. Includes everything in Premium plus automated price drop alerts."
                else "Track unlimited receipts, unlock full store return policies, and get advanced warranty protection.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Features List
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // "Scan unlimited receipts" (not "unlimited receipt scans*") so this doesn't read as
            // contradicting the active-item cap explained in the footnote below -- scanning
            // itself really is uncapped; only how many scanned items stay actively tracked at
            // once is limited.
            FeatureItem("Scan unlimited receipts*")
            FeatureItem("Instant store-specific policies")
            FeatureItem("Advanced AI warranty tracking")
            FeatureItem("Smart notifications")
            if (selectedTier == SubscriptionTier.PRO) {
                FeatureItem("Automated price drop alerts", isHighlight = true, icon = Icons.Default.AttachMoney)
                FeatureItem("Wishlist price tracking", isHighlight = true, icon = Icons.Default.TrendingDown)
                FeatureItem("Priority concierge support", isHighlight = true, icon = Icons.Default.RocketLaunch)
                FeatureItem("All ads removed", isHighlight = true)
            } else {
                FeatureItem("Ads removed")
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Pricing Options
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isDemoMode) {
                // DEMO MODE TILES
                val prefix = if (selectedTier == SubscriptionTier.PRO) "pro_" else "premium_"
                val monthlyPrice = if (selectedTier == SubscriptionTier.PRO) "$4.99" else "$2.99"
                val annualPrice = if (selectedTier == SubscriptionTier.PRO) "$39.99" else "$19.99"

                PricingCard(
                    title = "Monthly",
                    price = monthlyPrice,
                    subtitle = "Flexible",
                    isSelected = selectedProductId == "${prefix}monthly",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedProductId = "${prefix}monthly" }
                )
                PricingCard(
                    title = "Yearly",
                    price = annualPrice,
                    subtitle = "Best Value",
                    isSelected = selectedProductId == "${prefix}annual",
                    badgeText = "SAVE 33%",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedProductId = "${prefix}annual" }
                )
            } else {
                // REAL PRODUCTS FROM GOOGLE PLAY
                val monthlyProduct = remember(filteredProducts) {
                    filteredProducts.find { it.productId.contains("monthly") }
                }
                val annualProduct = remember(filteredProducts) {
                    filteredProducts.find { it.productId.contains("annual") }
                }
                // Computed from each plan's real Play Store price -- see
                // BillingUtils.calculateAnnualSavingsPercent's doc for why. null (rather than a
                // guessed figure) while either product is still loading, so the badge is simply
                // hidden instead of showing a wrong or stale percentage.
                val annualSavingsPercent = remember(monthlyProduct, annualProduct) {
                    BillingUtils.calculateAnnualSavingsPercent(monthlyProduct, annualProduct)
                }

                filteredProducts.sortedBy { it.productId.contains("monthly") }.forEach { product ->
                    val isAnnual = product.productId.contains("annual")
                    val isSelected = selectedProductId == product.productId
                    val offerInfo = BillingUtils.parseSubscriptionOffer(product)
                    
                    PricingCard(
                        title = offerInfo?.title ?: (if (isAnnual) "Yearly" else "Monthly"),
                        price = offerInfo?.formattedPrice ?: "...",
                        subtitle = offerInfo?.subtitle ?: (if (isAnnual) "Best Value" else "Flexible"),
                        isSelected = isSelected,
                        badgeText = if (isAnnual) annualSavingsPercent?.let { "SAVE $it%" } else null,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedProductId = product.productId }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Proration Hint for Upgrades
        if (currentTier == SubscriptionTier.PREMIUM && selectedTier == SubscriptionTier.PRO) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Your remaining Premium time will be applied as a credit toward this upgrade.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else if (isDemoMode) {
            Text(
                text = "Google Play products could not be loaded. Please ensure you are signed into a tester account. Showing demo prices for UI testing.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }

        Button(
            onClick = { 
                if (isDemoMode) {
                    android.util.Log.d("Paywall", "Demo purchase clicked: $selectedProductId")
                    onDismiss()
                } else {
                    products.find { it.productId == selectedProductId }?.let { onProductSelected(it) }
                }
            },
            enabled = !isLoading && selectedProductId != null && selectedTier != currentTier,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.Black
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            val buttonText = remember(selectedProductId, selectedTier, currentTier, products) {
                if (selectedProductId == null) return@remember "Select a Plan"
                
                if (selectedTier == currentTier) {
                    return@remember "Current Plan"
                }

                val actionText = when {
                    currentTier == SubscriptionTier.PREMIUM && selectedTier == SubscriptionTier.PRO -> "Upgrade to Pro"
                    currentTier == SubscriptionTier.PRO && selectedTier == SubscriptionTier.PREMIUM -> "Downgrade at renewal"
                    else -> if (isDemoMode) {
                        if (selectedProductId?.contains("annual") == true) "Subscribe Annually" else "Subscribe Monthly"
                    } else {
                        val product = products.find { it.productId == selectedProductId }
                        if (product != null) {
                            BillingUtils.parseSubscriptionOffer(product)?.ctaText ?: "Subscribe"
                        } else {
                            "Subscribe"
                        }
                    }
                }
                actionText
            }

            Text(
                text = buttonText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Subscription automatically renews. Cancel anytime in Google Play.\n*Track up to $maxActiveItems active return items at once",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun FeatureItem(
    text: String,
    isHighlight: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.Check
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = if (isHighlight) Color(0xFF6366F1).copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isHighlight) Color(0xFF6366F1) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Text(
            text = text,
            fontSize = 14.sp,
            color = if (isHighlight) Color(0xFF6366F1) else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun TierOption(
    label: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
fun PricingCard(
    title: String,
    price: String,
    subtitle: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    Box(modifier = modifier) {
        Card(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(16.dp)
                ),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = price,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (badgeText != null) {
            Surface(
                color = Color(0xFFE11D48), // Vibrant Red
                shape = RoundedCornerShape(topEnd = 16.dp, bottomStart = 12.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 0.dp, y = 0.dp),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = badgeText,
                    color = Color.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

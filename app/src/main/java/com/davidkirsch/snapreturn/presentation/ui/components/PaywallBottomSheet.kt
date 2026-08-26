package com.davidkirsch.snapreturn.presentation.ui.components

import android.app.Activity
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.ProductDetails
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallBottomSheet(
    onDismiss: () -> Unit,
    billingRepository: BillingRepository,
    activity: Activity,
    analyticsManager: AnalyticsManager = hiltViewModel<com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel>().analyticsManager
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val products by billingRepository.products.collectAsState()
    val subscriptionProducts = remember(products) {
        products.filter { it.productType == BillingClient.ProductType.SUBS }
    }
    
    // Track Paywall Impression
    LaunchedEffect(Unit) {
        analyticsManager.logPaywallOpened("unknown") // Default if not specified
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        PaywallContent(
            products = subscriptionProducts,
            onProductSelected = { 
                analyticsManager.logSubscriptionOptionClicked(it.productId)
                billingRepository.launchBillingFlow(activity, it)
                onDismiss()
            },
            onDismiss = onDismiss
        )
    }
}

@Composable
fun PaywallContent(
    products: List<ProductDetails>,
    onProductSelected: (ProductDetails) -> Unit,
    onDismiss: () -> Unit
) {
    // If products is empty (not yet loaded or dev mode), we use local state to simulate for UI demo
    val isDemoMode = products.isEmpty()
    val scrollState = rememberScrollState()
    
    var selectedProductId by remember { mutableStateOf<String?>(null) }
    
    // Auto-select yearly
    LaunchedEffect(products) {
        if (selectedProductId == null) {
            selectedProductId = if (isDemoMode) "annual" else {
                products.find { it.productId.contains("annual") }?.productId ?: products.firstOrNull()?.productId
            }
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
                Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Text(
            text = "Get SnapReturn Premium",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(4.dp))
        
        Text(
            text = "Track unlimited receipts, unlock full store return policies, and get advanced warranty protection",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Features List
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FeatureItem("Unlimited receipt scans")
            FeatureItem("Instant store-specific policies")
            FeatureItem("Advanced AI warranty tracking")
            FeatureItem("Priority smart notifications")
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Pricing Options
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isDemoMode) {
                // DEMO MODE TILES
                PricingCard(
                    title = "Monthly",
                    price = "$2.99",
                    subtitle = "Flexible",
                    isSelected = selectedProductId == "monthly",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedProductId = "monthly" }
                )
                PricingCard(
                    title = "Yearly",
                    price = "$19.99",
                    subtitle = "Best Value",
                    isSelected = selectedProductId == "annual",
                    badgeText = "SAVE 44%",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedProductId = "annual" }
                )
            } else {
                // REAL PRODUCTS FROM GOOGLE PLAY
                products.sortedBy { it.productId.contains("monthly") }.forEach { product ->
                    val isAnnual = product.productId.contains("annual")
                    val isSelected = selectedProductId == product.productId
                    val offerInfo = BillingUtils.parseSubscriptionOffer(product)
                    
                    PricingCard(
                        title = offerInfo?.title ?: (if (isAnnual) "Yearly" else "Monthly"),
                        price = offerInfo?.formattedPrice ?: "...",
                        subtitle = offerInfo?.subtitle ?: (if (isAnnual) "Best Value" else "Flexible"),
                        isSelected = isSelected,
                        badgeText = if (isAnnual) "SAVE 44%" else null,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedProductId = product.productId }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = { 
                if (isDemoMode) {
                    android.util.Log.d("Paywall", "Demo purchase clicked: $selectedProductId")
                    onDismiss()
                } else {
                    products.find { it.productId == selectedProductId }?.let { onProductSelected(it) }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.Black
            ),
            shape = RoundedCornerShape(16.dp),
            enabled = selectedProductId != null
        ) {
            val buttonText = remember(selectedProductId, products) {
                if (selectedProductId == null) return@remember "Select a Plan"
                if (isDemoMode) {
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

            Text(
                text = buttonText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Subscription automatically renews. Cancel anytime in Google Play.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun FeatureItem(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Text(
            text = text,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium
        )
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

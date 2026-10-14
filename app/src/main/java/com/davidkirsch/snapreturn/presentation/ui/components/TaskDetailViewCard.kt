package com.davidkirsch.snapreturn.presentation.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.davidkirsch.snapreturn.domain.model.*
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import com.davidkirsch.snapreturn.presentation.ui.utils.MerchantUtils
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import com.davidkirsch.snapreturn.presentation.utils.ShareHelper
import com.davidkirsch.snapreturn.ui.theme.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Composable
fun TaskDetailViewCard(
    task: ReceiptItem,
    priceDropInfo: PriceDropInfo? = null,
    subscriptionTier: SubscriptionTier = SubscriptionTier.FREE,
    onMarkAsReturned: (ReceiptItem) -> Unit = {},
    onRevertReturn: (ReceiptItem) -> Unit = {},
    onViewWarranty: (ReceiptItem) -> Unit = {},
//    onResetMatch: (ReceiptItem) -> Unit = {},
    barcodeManager: BarcodeManager,
    onSaveTask: (ReceiptItem) -> Unit = {},
    rewardedAdManager: com.davidkirsch.snapreturn.presentation.utils.RewardedAdManager? = null,
    onUpgradeClick: () -> Unit = {},
    onSearchProducts: suspend (query: String, merchant: String, brand: String?) -> List<GeminiReceiptParser.ProductSearchResult> = { _, _, _ -> emptyList() },
    onCorrectAndEnrich: suspend (itemId: Long, productId: String, stockImageUrl: String?, productTitle: String?, productBrand: String?) -> Result<ReceiptItem> = { _, _, _, _, _ -> Result.failure(Exception("Not implemented")) },
    // Whether the user has no ZIP code set (the product-match card then suggests adding one).
    showZipTip: Boolean = false,
    // Re-match from a product page link (pasted here, or shared to the app).
    onSearchFromLink: suspend (link: String, merchant: String) -> GeminiReceiptParser.LinkSearchResult =
        { _, _ -> GeminiReceiptParser.LinkSearchResult(error = "failed") },
    // A link shared to the app for THIS item (Share -> SnapReturn): searched as soon as shown.
    pendingProductLink: String? = null,
    onPendingProductLinkConsumed: () -> Unit = {}
) {
    val today = LocalDate.now()
    val context = LocalContext.current
    val coverageStatus = task.determineActiveCoverage(today)
    val merchantLogo = remember(task.merchantName) { MerchantUtils.getMerchantLogo(context, task.merchantName) }
    val barcodeBitmap = remember(task.barcodeValue, task.barcodeFormat) {
        task.barcodeValue?.takeIf { it.isNotBlank() }?.let { value ->
            barcodeManager.generateCleanBarcode(value, task.barcodeFormat)
        }
    }

    val hasBarcode = !task.barcodeValue.isNullOrBlank() && barcodeBitmap != null
    val hasReceipt = !task.imageUri.isNullOrBlank()

    // Price-drop state, hoisted here (rather than only inside the "PRICE DROP
    // BANNER & CTA" section below) so the hero card's red savings banner and
    // that section's PriceDropBanner can share one derivation instead of
    // computing it twice.
    val isProTier = subscriptionTier == SubscriptionTier.PRO
    val isTempTrackingActive = task.priceTrackingActive && task.priceTrackingUntil != null && task.priceTrackingUntil > System.currentTimeMillis()
    val isPriceTrackingActive = isProTier || isTempTrackingActive
    val isReturnWindowActive = !task.isReturned && (task.returnDeadlineDate != null && !today.isAfter(task.returnDeadlineDate!!))

    val currentListing = task.marketListings.firstOrNull { it.price > 0 }
    val derivedPriceDrop = if (!isPriceTrackingActive) {
        null
    } else {
        priceDropInfo
            ?: currentListing?.let {
                PriceDropInfo(
                    receiptId = task.receiptId,
                    itemId = task.id,
                    cheaperPrice = it.price,
                    merchantName = it.seller,
                    shoppingUrl = it.shopping_url,
                    listingsJson = null
                )
            }
            ?: if (task.lastAlertedPrice != null && task.lastAlertedPrice < task.unitPrice) {
                PriceDropInfo(
                    receiptId = task.receiptId,
                    itemId = task.id,
                    cheaperPrice = task.lastAlertedPrice,
                    merchantName = task.lastAlertedMerchant ?: "Another Retailer",
                    shoppingUrl = task.lastAlertedUrl ?: "",
                    listingsJson = task.lastAlertedListingsJson
                )
            } else null
    }

    val heroPriceListings = remember(derivedPriceDrop?.listingsJson, task.marketListings) {
        val parsedFromInfo = derivedPriceDrop?.listingsJson?.let { PriceDropListing.parseListingsJson(it) } ?: emptyList()
        when {
            parsedFromInfo.isNotEmpty() -> parsedFromInfo
            task.marketListings.any { it.seller.isNotEmpty() || it.price > 0 } -> task.marketListings
            derivedPriceDrop != null -> listOf(PriceDropListing(derivedPriceDrop.cheaperPrice, derivedPriceDrop.merchantName, derivedPriceDrop.shoppingUrl))
            else -> emptyList()
        }
    }.take(3)
    val heroFirstListing = heroPriceListings.firstOrNull()
    val heroFirstListingMatchesMerchant = heroFirstListing?.let { isMerchantMatch(it.seller, task.merchantName) } == true
    // Only an actionable, same-merchant drop counts as "savings" worth a red
    // banner -- a cheaper price at a different retailer isn't something this
    // purchase's receipt can get price-matched or rebought-and-returned against.
    // isPriceTrackingActive is required too so this stays in lockstep with the
    // PriceDropBanner section below, which only renders at all when tracking
    // is active -- without it the hero ribbon could show even while the lower
    // banner is hidden entirely (e.g. free tier with tracking expired).
    val heroHasPriceDrop = isReturnWindowActive && isPriceTrackingActive && heroFirstListingMatchesMerchant &&
        heroFirstListing?.let { it.price > 0 && (task.unitPrice <= 0.0 || it.price < task.unitPrice) } == true
    val heroSavingsAmount = if (heroHasPriceDrop && task.unitPrice > 0.0) {
        heroFirstListing?.let { (task.unitPrice - it.price).coerceAtLeast(0.0) }
    } else null

    var showFullImage by remember { mutableStateOf(false) }
    var showFullStockImage by remember { mutableStateOf(false) }
    var showFullBarcode by remember { mutableStateOf(false) }

    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            TealPrimary,
            DarkTeal,
            Color(0xFF0F3A40)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        // 1. LIQUIDGLASS HERO HEADER SHOWCASE CARD
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = DarkTeal,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Wraps the card's normal content plus the diagonal savings ribbon so
            // the ribbon can use Modifier.align/offset against the whole card --
            // Surface clips everything drawn here to its own rounded shape, which
            // is what keeps the oversized rotated ribbon from spilling past the
            // card's rounded corners.
            Box {
                Box(
                    modifier = Modifier
                        .background(gradientBrush)
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (!task.merchantFaviconUrl.isNullOrBlank()) {
                                    Surface(
                                        modifier = Modifier.size(28.dp),
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color.White.copy(alpha = 0.15f)
                                    ) {
                                        AsyncImage(
                                            model = task.merchantFaviconUrl,
                                            contentDescription = task.merchantName,
                                            modifier = Modifier.fillMaxSize().padding(3.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                } else if (merchantLogo != null) {
                                    Image(
                                        painter = painterResource(id = merchantLogo),
                                        contentDescription = task.merchantName,
                                        modifier = Modifier.height(22.dp).widthIn(max = 70.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = task.merchantName.uppercase(),
                                    style = AppTextStyles.TitleLabel,
                                    color = MintAccent,
                                    letterSpacing = 1.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            val daysUntil = task.returnDeadlineDate?.let { ChronoUnit.DAYS.between(today, it) }
                            val (badgeBg, badgeBorder, badgeTextColor, badgeText) = when {
                                task.isReturned -> Quadruple(
                                    Color(0xFF00B259).copy(alpha = 0.25f),
                                    Color(0xFF00B259),
                                    Color.White,
                                    "✓ Returned"
                                )
                                // A verified 0-day policy means the item was confirmed
                                // non-returnable, distinct from an unknown or expired window.
                                task.returnPolicyDays == 0 -> Quadruple(
                                    Color.White.copy(alpha = 0.12f),
                                    Color.White.copy(alpha = 0.25f),
                                    Color.White.copy(alpha = 0.8f),
                                    "No Returns Accepted"
                                )
                                daysUntil == null -> Quadruple(
                                    Color.White.copy(alpha = 0.12f),
                                    Color.White.copy(alpha = 0.25f),
                                    Color.White.copy(alpha = 0.8f),
                                    "Window Unknown"
                                )
                                daysUntil < 0 -> Quadruple(
                                    Color.White.copy(alpha = 0.12f),
                                    Color.White.copy(alpha = 0.25f),
                                    Color.White.copy(alpha = 0.8f),
                                    "Return Window Expired"
                                )
                                daysUntil == 0L -> Quadruple(
                                    Color(0xFFE11D48).copy(alpha = 0.3f),
                                    Color(0xFFE11D48),
                                    Color.White,
                                    "⚡ Return Today"
                                )
                                daysUntil <= 3 -> Quadruple(
                                    Color(0xFFE11D48).copy(alpha = 0.3f),
                                    Color(0xFFE11D48),
                                    Color.White,
                                    "⚡ Return in $daysUntil Days"
                                )
                                else -> Quadruple(
                                    Color.White.copy(alpha = 0.15f),
                                    MintAccent.copy(alpha = 0.5f),
                                    MintAccent,
                                    "⏱️ Return in $daysUntil Days"
                                )
                            }

                            Surface(
                                color = badgeBg,
                                border = BorderStroke(1.dp, badgeBorder),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = AppTextStyles.TitleLabel,
                                    color = badgeTextColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (task.stockImageUrl.isNotBlank()) {
                                Surface(
                                    modifier = Modifier.size(80.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                    shadowElevation = 2.dp
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clickable { showFullStockImage = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(
                                            model = task.stockImageUrl,
                                            contentDescription = task.itemName,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(6.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.itemName,
                                    style = AppTextStyles.TitleLabel,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = CurrencyFormatter.format(task.totalPrice, task.currency),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MintAccent
                                )
                                Text(
                                    text = "Purchased ${task.purchaseDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}",
                                    style = AppTextStyles.Caption,
                                    color = Color.White.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }

                // Diagonal red "savings" ribbon across the card's bottom-left
                // corner, overlapping the product photo -- heroHasPriceDrop /
                // heroSavingsAmount are derived near the top of this composable.
                if (heroHasPriceDrop && heroSavingsAmount != null && heroSavingsAmount > 0.0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = (-60).dp, y = (-15).dp)
                            .rotate(45f)
                            .background(Color(0xFFE11D48))
                            .width(190.dp)
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Save ${CurrencyFormatter.format(heroSavingsAmount, task.currency)}",
                            style = AppTextStyles.TitleLabel,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // PRO-only "Not right item?" Correction CTA
        val coroutineScope = rememberCoroutineScope()
        var showCorrectionDialog by remember { mutableStateOf(false) }
        var editMerchant by remember { mutableStateOf(task.merchantName) }
        var editTitle by remember { mutableStateOf(task.itemName) }
        var editBrand by remember { mutableStateOf(task.brand ?: "") }
        var isSearching by remember { mutableStateOf(false) }
        var searchResults by remember { mutableStateOf<List<GeminiReceiptParser.ProductSearchResult>?>(null) }
        var selectedProductForDetail by remember { mutableStateOf<GeminiReceiptParser.ProductSearchResult?>(null) }
        var pendingUnlockPriceTrackingAfterMatch by remember { mutableStateOf(false) }
        // The exact text the current search was run with (the dialog's input), shown in the
        // loading overlay, plus a countdown to the longest the search can take.
        var searchedQuery by remember { mutableStateOf("") }
        // The server searches Amazon (not Google Shopping) for a receipt re-match when the
        // merchant is Amazon -- same whole-word check as its matchesMerchant(), so "Amazon",
        // "Amazon.com" and "Amazon Marketplace" count but a store like "On" doesn't.
        val searchSourceName = remember(task.merchantName) {
            if (Regex("""\bamazon\b""").containsMatchIn(task.merchantName.lowercase())) "Amazon" else "Google Shopping"
        }
        var searchSecondsLeft by remember { mutableIntStateOf(MAX_PRODUCT_SEARCH_SECONDS) }
        LaunchedEffect(isSearching, selectedProductForDetail) {
            if (isSearching && selectedProductForDetail == null) {
                searchSecondsLeft = MAX_PRODUCT_SEARCH_SECONDS
                while (searchSecondsLeft > 0) {
                    kotlinx.coroutines.delay(1000)
                    searchSecondsLeft--
                }
            }
        }

        // Right after a scan the server works out which product this is at the store
        // (matchReceiptItemsOnScan). When it isn't sure -- or couldn't find it -- the user
        // confirms the suggestion, searches, or scans the product's barcode.
        val runBarcodeSearch: (String) -> Unit = { upc ->
            editMerchant = task.merchantName
            editTitle = task.itemName
            editBrand = task.brand ?: ""
            searchedQuery = upc
            isSearching = true
            coroutineScope.launch {
                val results = onSearchProducts(upc, task.merchantName, null)
                isSearching = false
                searchResults = results
            }
        }
        val startBarcodeScan: () -> Unit = {
            launchProductBarcodeScan(
                context = context,
                onResult = runBarcodeSearch,
                onError = { e ->
                    android.util.Log.w("TaskDetailViewCard", "Barcode scan failed", e)
                    android.widget.Toast.makeText(
                        context,
                        "Couldn't read a product barcode. Try again, or search instead.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            )
        }
        // "Use a product link": the user pastes (or shares to the app) the item's page on the
        // store's site/app; the server reads the exact product name / model number from it.
        var showLinkDialog by remember { mutableStateOf(false) }
        val runLinkSearch: (String) -> Unit = { link ->
            editMerchant = task.merchantName
            editTitle = task.itemName
            editBrand = task.brand ?: ""
            searchedQuery = "your link"
            isSearching = true
            coroutineScope.launch {
                val result = onSearchFromLink(link, task.merchantName)
                isSearching = false
                when {
                    result.error == "no_link" -> android.widget.Toast.makeText(context,
                        "That doesn't look like a product link. Copy the link from the item's page and try again.",
                        android.widget.Toast.LENGTH_LONG).show()
                    result.error != null && result.products.isEmpty() -> android.widget.Toast.makeText(context,
                        "Couldn't read that link. Try the barcode or a search instead.",
                        android.widget.Toast.LENGTH_LONG).show()
                    else -> {
                        val otherStore = result.linkStore
                        if (otherStore != null && !otherStore.equals(task.merchantName, ignoreCase = true) &&
                            !task.merchantName.contains(otherStore, ignoreCase = true) &&
                            !otherStore.contains(task.merchantName, ignoreCase = true)) {
                            android.widget.Toast.makeText(context,
                                "That link is from $otherStore. We looked for the same product at ${task.merchantName}.",
                                android.widget.Toast.LENGTH_LONG).show()
                        }
                        searchResults = result.products
                    }
                }
            }
        }
        LaunchedEffect(pendingProductLink) {
            if (!pendingProductLink.isNullOrBlank()) {
                onPendingProductLinkConsumed()
                runLinkSearch(pendingProductLink)
            }
        }
        if (showLinkDialog) {
            ProductLinkDialog(
                storeName = task.merchantName,
                onDismiss = { showLinkDialog = false },
                onSubmit = { link ->
                    showLinkDialog = false
                    showCorrectionDialog = false
                    runLinkSearch(link)
                }
            )
        }

        if (task.needsProductMatchCard()) {
            ProductMatchCard(
                item = task,
                isBusy = isSearching,
                onConfirm = { match ->
                    val confirmedId = match.productId ?: return@ProductMatchCard
                    coroutineScope.launch {
                        isSearching = true
                        onCorrectAndEnrich(
                            task.id.toLongOrNull() ?: 0L,
                            confirmedId,
                            match.imageUrl,
                            match.title,
                            task.brand
                        )
                        isSearching = false
                    }
                },
                onSearch = { prefill ->
                    editMerchant = task.merchantName
                    editTitle = prefill
                    editBrand = ""
                    showCorrectionDialog = true
                },
                onScanBarcode = startBarcodeScan,
                showZipTip = showZipTip,
                onUseLink = { showLinkDialog = true }
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Only offer "re-match" once there's a matched product to correct. Before that,
        // the product-match card above has its own search / barcode / link options.
        if (subscriptionTier == SubscriptionTier.PRO && !task.isCorrected &&
            !task.productId.isNullOrBlank()
        ) {
            Button(
                onClick = {
                    // Start each correction from the item as it is now, then search with
                    // exactly what the user types in the dialog.
                    editMerchant = task.merchantName
                    editTitle = task.itemName
                    editBrand = task.brand ?: ""
                    showCorrectionDialog = true
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Not right item? Correct & re-match", style = AppTextStyles.TitleLabel)
            }
        }

        if (showCorrectionDialog) {
            Dialog(
                onDismissRequest = { showCorrectionDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Header row with close button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Correct Item Details",
                                        style = AppTextStyles.ScreenHeader,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Refine search terms for accurate matching",
                                        style = AppTextStyles.Caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showCorrectionDialog = false },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                        OutlinedTextField(
                            value = editMerchant,
                            onValueChange = { editMerchant = it },
                            label = { Text("Merchant / Retailer Name") },
                            leadingIcon = { Icon(Icons.Default.Storefront, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp)
                        )

                        OutlinedTextField(
                            value = editTitle,
                            onValueChange = { editTitle = it },
                            label = { Text("Item Title") },
                            leadingIcon = { Icon(Icons.Default.ShoppingBag, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        )

                        OutlinedTextField(
                            value = editBrand,
                            onValueChange = { editBrand = it },
                            label = { Text("Brand (Optional)") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp)
                        )

                        TextButton(
                            onClick = { showLinkDialog = true },
                            enabled = !isSearching,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Link, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Have a link to the product? Use it instead", style = AppTextStyles.Caption,
                                fontWeight = FontWeight.Bold)
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showCorrectionDialog = false },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Cancel", fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    val title = editTitle.trim()
                                    val merchant = editMerchant.trim()
                                    val brand = editBrand.trim().takeIf { it.isNotBlank() }
                                    searchedQuery = listOfNotNull(brand?.takeIf { !title.contains(it, ignoreCase = true) }, title).joinToString(" ")
                                    isSearching = true
                                    coroutineScope.launch {
                                        val results = onSearchProducts(title, merchant, brand)
                                        isSearching = false
                                        showCorrectionDialog = false
                                        searchResults = results
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(14.dp),
                                enabled = !isSearching && editTitle.isNotBlank() && editMerchant.isNotBlank()
                            ) {
                                if (isSearching) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                        Text("Searching...", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Text("Search Products", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Searching Product Candidates Loading Dialog Overlay
        if (isSearching && searchResults == null && selectedProductForDetail == null) {
            Dialog(
                onDismissRequest = { },
                properties = DialogProperties(
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false,
                    usePlatformDefaultWidth = false
                )
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 4.dp,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }

                        Text(
                            text = "Searching Product Candidates...",
                            style = AppTextStyles.ScreenHeader,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "Finding matching products on $searchSourceName for '${searchedQuery.ifBlank { task.itemName }}'...",
                            style = AppTextStyles.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("🔎", fontSize = 12.sp)
                                Text(
                                    text = "$searchSourceName Search",
                                    style = AppTextStyles.TitleLabel,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Countdown to the longest this search can take (the server's limit).
                        LinearProgressIndicator(
                            progress = { searchSecondsLeft / MAX_PRODUCT_SEARCH_SECONDS.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        )
                        Text(
                            text = if (searchSecondsLeft > 0) {
                                "Up to %d:%02d left · usually much sooner".format(searchSecondsLeft / 60, searchSecondsLeft % 60)
                            } else {
                                "Almost done…"
                            },
                            style = AppTextStyles.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Visual Product Picker Dialog (Phase 1 Results - Polished Card Grid)
        if (searchResults != null) {
            Dialog(
                onDismissRequest = { searchResults = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .fillMaxHeight(0.85f),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Select Correct Item",
                                        style = AppTextStyles.ScreenHeader,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Choose the exact match from $searchSourceName",
                                        style = AppTextStyles.Caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = { searchResults = null },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                        if (searchResults.orEmpty().isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("🔍", fontSize = 36.sp)
                                    Text(
                                        text = "No matching products found",
                                        style = AppTextStyles.TitleLabel
                                    )
                                    Text(
                                        text = "Try a shorter name with the model number, or leave the brand blank.",
                                        style = AppTextStyles.Caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    if (showZipTip) {
                                        Text(
                                            text = "Tip: add your ZIP code in Settings → Shopping Region & " +
                                                "Currency so we can check stores near you. Some stores " +
                                                "only show prices for a specific area.",
                                            style = AppTextStyles.Caption,
                                            color = MaterialTheme.colorScheme.primary,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 24.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                itemsIndexed(
                                    items = searchResults.orEmpty(),
                                    span = { index, product ->
                                        val isFirstItemMerchantMatch = index == 0 && isMerchantMatch(product.seller, task.merchantName)
                                        if (isFirstItemMerchantMatch) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                                    }
                                ) { index, product ->
                                    val isFirstItemMerchantMatch = index == 0 && isMerchantMatch(product.seller, task.merchantName)

                                    if (isFirstItemMerchantMatch) {
                                        // Sleek, horizontal Hero Card for the matching item
                                        Card(
                                            shape = RoundedCornerShape(18.dp),
                                            border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.35f)),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFF8B5CF6).copy(alpha = 0.12f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedProductForDetail = product
                                                }
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                // Hero Badge Header Row
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = Color(0xFF7C3AED)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Filled.GpsFixed,
                                                                contentDescription = null,
                                                                tint = Color.White,
                                                                modifier = Modifier.size(10.dp)
                                                            )
                                                            Text(
                                                                text = "LIKELY PURCHASED ITEM",
                                                                style = AppTextStyles.TitleLabel,
                                                                color = Color.White,
                                                                letterSpacing = 0.5.sp
                                                            )
                                                        }
                                                    }

                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = Color(0xFF7C3AED).copy(alpha = 0.15f)
                                                    ) {
                                                        Text(
                                                            text = product.seller,
                                                            style = AppTextStyles.TitleLabel,
                                                            color = Color(0xFF7C3AED),
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                }

                                                // Content Row: Product Image + Product Details
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = Color.White,
                                                        modifier = Modifier.size(90.dp)
                                                    ) {
                                                        AsyncImage(
                                                            model = product.imageUrl,
                                                            contentDescription = product.title,
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .padding(6.dp),
                                                            contentScale = ContentScale.Fit
                                                        )
                                                    }

                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Text(
                                                            text = product.title,
                                                            style = AppTextStyles.TitleLabel,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )

                                                        if (product.price != null && product.price > 0) {
                                                            Text(
                                                                text = CurrencyFormatter.format(product.price, task.currency),
                                                                fontSize = 16.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = Color(0xFF7C3AED)
                                                            )
                                                        }

                                                        Text(
                                                            text = "💡 Matches receipt merchant (${task.merchantName})",
                                                            style = AppTextStyles.Caption,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        // Standard grid card
                                        Card(
                                            shape = RoundedCornerShape(18.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedProductForDetail = product
                                                }
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = Color.White,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(115.dp)
                                                ) {
                                                    AsyncImage(
                                                        model = product.imageUrl,
                                                        contentDescription = product.title,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(6.dp),
                                                        contentScale = ContentScale.Fit
                                                    )
                                                }

                                                Text(
                                                    text = product.title,
                                                    style = AppTextStyles.TitleLabel,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (product.price != null && product.price > 0) {
                                                        Text(
                                                            text = CurrencyFormatter.format(product.price, task.currency),
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                                    ) {
                                                        Text(
                                                            text = product.seller,
                                                            style = AppTextStyles.TitleLabel,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        selectedProductForDetail?.let { selectedProduct ->
            ProductDetailDialog(
                product = selectedProduct,
                currencyCode = task.currency,
                isLoading = isSearching,
                onConfirm = {
                    coroutineScope.launch {
                        isSearching = true
                        val itemIdLong = task.id.toLongOrNull() ?: 0L
                        val enrichResult = onCorrectAndEnrich(
                            itemIdLong,
                            selectedProduct.productId,
                            selectedProduct.imageUrl,
                            selectedProduct.title,
                            editBrand.takeIf { it.isNotBlank() } ?: task.brand
                        )

                        var currentTask = enrichResult.getOrNull() ?: task.copy(
                            productId = selectedProduct.productId,
                            stockImageUrl = selectedProduct.imageUrl ?: task.stockImageUrl,
                            isCorrected = true
                        )

                        if (pendingUnlockPriceTrackingAfterMatch) {
                            val expiryMs = System.currentTimeMillis() + (1 * 24 * 60 * 60 * 1000L)
                            currentTask = currentTask.copy(
                                priceTrackingActive = true,
                                priceTrackingUntil = expiryMs
                            )
                            onSaveTask(currentTask)
                            pendingUnlockPriceTrackingAfterMatch = false
                        }

                        isSearching = false
                        selectedProductForDetail = null
                        searchResults = null
                    }
                },
                onCancel = {
                    selectedProductForDetail = null
                }
            )
        }

        // PRICE DROP BANNER & CTA
        // isProTier / isTempTrackingActive / isPriceTrackingActive / isReturnWindowActive
        // are hoisted above (before the hero card) so the hero banner and this
        // section derive price-drop state from the same values.

        var showDetailRewardedAdDialog by remember { mutableStateOf(false) }

        // Price-drop tracking (the free-tier ad CTA, and the "tracking active"
        // banner for anyone who already watched one) only makes sense while the
        // item can still be returned -- once it's past the return window (e.g. now
        // only in a warranty state), there's no return decision left for a price
        // drop to inform, so don't show either state. Matches the gate already used
        // below for the PriceDropBanner, and TaskList.kt's compact showDeal flag.
        if (!isProTier && isReturnWindowActive) {
            if (isTempTrackingActive) {
                val remainingMs = (task.priceTrackingUntil ?: 0L) - System.currentTimeMillis()
                val remainingHours = ((remainingMs + (1000 * 60 * 60 - 1)) / (1000 * 60 * 60)).coerceAtLeast(0)
                val lowestMarketPrice = task.marketListings.map { it.price }.filter { it > 0 }.minOrNull() ?: task.lastAlertedPrice
                val userPaidLowest = lowestMarketPrice != null && lowestMarketPrice >= task.unitPrice

                Surface(
                    color = PrimaryEmerald.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, PrimaryEmerald.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TrackChanges,
                                contentDescription = null,
                                tint = PrimaryEmerald,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = "1-Day Price Drop Tracking Active",
                                    style = AppTextStyles.TitleLabel,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Automated price drop monitoring active for this item ($remainingHours hrs remaining).",
                                    style = AppTextStyles.Caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (userPaidLowest && lowestMarketPrice != null) {
                            Surface(
                                color = PrimaryEmerald.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Sell,
                                        contentDescription = null,
                                        tint = PrimaryEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "You paid the lowest price! Current market price is ${CurrencyFormatter.format(lowestMarketPrice, task.currency)}.",
                                        style = AppTextStyles.Body,
                                        color = PrimaryEmerald
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Card(
                    onClick = { showDetailRewardedAdDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.3f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(40.dp),
                                shape = CircleShape,
                                color = Color(0xFFF59E0B).copy(alpha = 0.12f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("📉", fontSize = 20.sp)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable Price Drop Alerts for 1 Day",
                                    style = AppTextStyles.TitleLabel,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Watch a short video ad to track automated price drops for '${task.itemName}' for 1 day.",
                                    style = AppTextStyles.Caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = { showDetailRewardedAdDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = if (isSystemInDarkTheme()) Color.Black else Color.White
                            )
                        ) {
                            Text(
                                text = "Watch Video to Track Prices (24h) 🎬",
                                style = AppTextStyles.TitleLabel
                            )
                        }
                    }
                }
            }
        }

        // Prefer the item's own marketListings -- kept in sync with the
        // current price at the tracked retailer on every automatic check,
        // drop or not (see checkSingleProductPrice/processUserPrices) --
        // over the transient priceDropInfo prop (only set right after a
        // price-drop push notification tap) or the legacy lastAlertedPrice
        // fallback (only ever set when a drop was seen, so it can go stale
        // once the price recovers). null here means no check has resolved
        // a listing yet, which the banner renders as "still monitoring".
        // currentListing / derivedPriceDrop are hoisted above (before the hero card).

        // Always show the radar while tracking is active and the return
        // window is open, even with no drop yet, so the user always knows
        // monitoring is happening -- not just when there's a deal to show.
        // ...but only once a real product is matched -- before that we aren't
        // actually monitoring anything, so don't claim we are.
        if (isReturnWindowActive && isPriceTrackingActive && !task.productId.isNullOrBlank()) {
            // Chrome Custom Tabs -- same in-app feel as the wishlist ListingRow's
            // "View Deal" button, instead of a plain ACTION_VIEW intent that hands
            // the user off to their default browser app entirely.
            val priceDropPrimaryColor = MaterialTheme.colorScheme.primary.toArgb()
            PriceDropBanner(
                priceDropInfo = derivedPriceDrop,
                monitoringMerchantName = task.merchantName,
                currency = task.currency,
                marketListings = task.marketListings,
                itemMerchantName = task.merchantName,
                unitPrice = task.unitPrice,
                onViewDeal = { url ->
                    com.davidkirsch.snapreturn.presentation.utils.DealLinkOpener.open(
                        context = context,
                        rawUrl = url,
                        fallbackQuery = "${task.itemName} ${task.merchantName}",
                        toolbarColor = priceDropPrimaryColor
                    )
                }
            )
        }

        if (showDetailRewardedAdDialog) {
            RewardedAdDialog(
                itemName = task.itemName,
                rewardedAdManager = rewardedAdManager,
                onDismiss = { showDetailRewardedAdDialog = false },
                onRewardEarned = {
                    showDetailRewardedAdDialog = false
                    if (!task.productId.isNullOrBlank()) {
                        val expiryMs = System.currentTimeMillis() + (1 * 24 * 60 * 60 * 1000L)
                        val updatedTask = task.copy(
                            priceTrackingActive = true,
                            priceTrackingUntil = expiryMs
                        )
                        onSaveTask(updatedTask)
                    } else {
                        // Product ID is missing: search products so user can select the exact match first
                        pendingUnlockPriceTrackingAfterMatch = true
                        searchedQuery = task.itemName
                        isSearching = true
                        coroutineScope.launch {
                            val results = onSearchProducts(task.itemName, task.merchantName, task.brand)
                            isSearching = false
                            if (results.isNotEmpty()) {
                                searchResults = results
                            } else {
                                // Fallback if no candidate search results found
                                val expiryMs = System.currentTimeMillis() + (1 * 24 * 60 * 60 * 1000L)
                                val updatedTask = task.copy(
                                    priceTrackingActive = true,
                                    priceTrackingUntil = expiryMs
                                )
                                onSaveTask(updatedTask)
                                pendingUnlockPriceTrackingAfterMatch = false
                            }
                        }
                    }
                },
                onUpgradeClick = {
                    showDetailRewardedAdDialog = false
                    onUpgradeClick()
                }
            )
        }

        // 2. QUICK ACTIONS TOOLBAR ("Nice looking buttons for Barcode & Receipt")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "QUICK ACTIONS",
                    color = MaterialTheme.colorScheme.primary,
                    style = AppTextStyles.TitleLabel,
                    letterSpacing = 1.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionButton(
                    icon = Icons.Default.Receipt,
                    title = "Barcode",
                    subtitle = if (hasBarcode) ("Scan Barcode") else "No Barcode",
                    enabled = hasBarcode,
                    onClick = { showFullBarcode = true },
                    modifier = Modifier.weight(1f)
                )

                QuickActionButton(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "View Receipt",
                    subtitle = if (hasReceipt) "Proof Image" else "No Receipt",
                    enabled = hasReceipt,
                    onClick = { showFullImage = true },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (task.hasWarranty) {
                    QuickActionButton(
                        icon = Icons.Default.Security,
                        title = "Warranty",
                        subtitle = "Passport",
                        enabled = true,
                        onClick = { onViewWarranty(task) },
                        modifier = Modifier.weight(1f)
                    )
                }

                QuickActionButton(
                    icon = Icons.Default.Share,
                    title = "Share Proof",
                    subtitle = "Export PDF",
                    enabled = true,
                    onClick = { coroutineScope.launch { ShareHelper.shareProofOfPurchase(context, task) } },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. SMART COVERAGE ADVISOR CARD
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val (statusText, statusColor) = when {
                    task.isReturned -> "Completed" to Color(0xFF00B259)
                    coverageStatus is CoverageStatus.StoreReturnWindowActive -> {
                        val days = ChronoUnit.DAYS.between(today, coverageStatus.expiry)
                        (if (days <= 3) "Expiring Soon" else "Active") to (if (days <= 3) Color(0xFFE11D48) else Color(0xFF00B259))
                    }
                    coverageStatus is CoverageStatus.PrimaryStorePlanActive -> "Active Plan" to Color(0xFF00B259)
                    coverageStatus is CoverageStatus.ManufacturerWarrantyActive -> "Active Warranty" to Color(0xFF00B259)
                    coverageStatus is CoverageStatus.CreditCardExtendedActive -> "Card Extension" to Color(0xFF00B259)
                    coverageStatus is CoverageStatus.CreditCardPurchaseProtectionActive -> "Purchase Protection" to Color(0xFF00B259)
                    else -> "Expired" to Color.Gray
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🛡️ SMART COVERAGE ADVISOR",
                        color = MaterialTheme.colorScheme.primary,
                        style = AppTextStyles.TitleLabel,
                        letterSpacing = 0.8.sp
                    )
                    Surface(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = statusColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = statusText.uppercase(),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = AppTextStyles.Caption,
                            color = statusColor,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (task.isReturned) {
                    CoverageRow(
                        title = "Item Returned",
                        color = statusColor,
                        subtitle = "Returned on ${task.returnedAt?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM dd, yyyy")) } ?: "Unknown"}"
                    )
                } else {
                    when (coverageStatus) {
                        is CoverageStatus.StoreReturnWindowActive -> {
                            val days = ChronoUnit.DAYS.between(today, coverageStatus.expiry)
                            CoverageRow(
                                title = "Retailer Return Window",
                                color = statusColor,
                                subtitle = "Return deadline ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))} ($days days left)"
                            )
                        }
                        is CoverageStatus.PrimaryStorePlanActive -> {
                            CoverageRow(
                                title = coverageStatus.provider,
                                color = statusColor,
                                subtitle = "Protection plan active until ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM yyyy"))}"
                            )
                        }
                        is CoverageStatus.ManufacturerWarrantyActive -> {
                            CoverageRow(
                                title = "Manufacturer Warranty",
                                color = statusColor,
                                subtitle = "OEM coverage active until ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                            )
                        }
                        is CoverageStatus.CreditCardExtendedActive -> {
                            CoverageRow(
                                title = coverageStatus.provider,
                                color = statusColor,
                                subtitle = "Card extension active until ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                            )
                        }
                        is CoverageStatus.CreditCardPurchaseProtectionActive -> {
                            CoverageRow(
                                title = coverageStatus.provider,
                                color = statusColor,
                                subtitle = "Purchase protection active until ${coverageStatus.expiry.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))}"
                            )
                        }
                        CoverageStatus.Expired -> {
                            CoverageRow(
                                title = "Coverage Ended",
                                color = statusColor,
                                subtitle = "All standard return and warranty windows have passed"
                            )
                        }
                        CoverageStatus.Returned -> {
                            CoverageRow(
                                title = "Item Returned",
                                color = statusColor,
                                subtitle = "Returned on ${task.returnedAt?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM dd, yyyy")) } ?: "Unknown"}"
                            )
                        }
                    }
                }

                if (task.hasWarranty) {
                    Button(
                        onClick = { onViewWarranty(task) },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        shape = RoundedCornerShape(14.dp),
                        elevation = null
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Warranty Passport", style = AppTextStyles.TitleLabel)
                    }
                }

                val isVerifiedSource = task.returnPolicyVerified ||
                        task.returnPolicySource == "receipt" ||
                        task.returnPolicySource == "override" ||
                        task.isDeadlineManuallyEdited
                // Merchant Policy, Verification/Estimate Status, Source URL & Statutory Rights
                val isEstimate = !isVerifiedSource
                val sourceUrl = task.returnPolicySourceUrl
                    ?: MerchantUtils.getMerchantDomain(task.merchantName)?.let { "https://$it" }
                val context = LocalContext.current

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (task.returnDeadlineDate == null) {
                                    "Return window unknown"
                                } else if (isEstimate) {
                                    "Return Policy (Estimated)"
                                } else {
                                    "Merchant Return Policy"
                                },
                                style = AppTextStyles.TitleLabel,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (isEstimate && task.returnDeadlineDate != null) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "ESTIMATE",
                                        style = AppTextStyles.TitleLabel,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (task.returnDeadlineDate == null) {
                            Text(
                                text = "Specific return deadline not verified by merchant.",
                                style = AppTextStyles.Caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (!sourceUrl.isNullOrBlank()) {
                            val formattedUrl = if (sourceUrl.startsWith("http://") || sourceUrl.startsWith("https://")) sourceUrl else "https://$sourceUrl"
                            TextButton(
                                onClick = {
                                    try {
                                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(formattedUrl))
                                        context.startActivity(intent)
                                    } catch (_: Exception) {}
                                },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (task.returnPolicySourceUrl != null) "View Merchant Policy Page" else "Visit ${task.merchantName} Website",
                                    style = AppTextStyles.TitleLabel,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (!task.statutoryRightsSummary.isNullOrBlank()) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                            )
                            Text(
                                text = "⚖️ Statutory Legal Rights:",
                                style = AppTextStyles.TitleLabel,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = task.statutoryRightsSummary,
                                style = AppTextStyles.Body,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }

        // 4. CATEGORY CARD
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            val displayCategory = if (task.category == "Returned Items") {
                task.originalCategory?.takeIf { it.isNotBlank() && it != "Returned Items" } ?: "Other"
            } else {
                task.category
            }
            DetailItem("Category", displayCategory, Modifier.padding(20.dp))
        }

        // 5. PRIMARY ACTION BUTTON
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            if (!task.isReturned) {
                Button(
                    onClick = { onMarkAsReturned(task) },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = if (isSystemInDarkTheme()) Color.Black else Color.White
                    ),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Mark as Returned", style = AppTextStyles.TitleLabel)
                }
            } else {
                OutlinedButton(
                    onClick = { onRevertReturn(task) },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Revert to Active", style = AppTextStyles.TitleLabel)
                }
            }
        }

        Spacer(modifier = Modifier.height(100.dp))
    }

    // Full Image Viewer Dialog (Receipt)
    if (showFullImage && task.imageUri != null) {
        Dialog(
            onDismissRequest = { showFullImage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
                ZoomableImage(model = task.imageUri, contentDescription = "Full Receipt", modifier = Modifier.fillMaxSize().padding(16.dp))
                IconButton(onClick = { showFullImage = false }, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    Icon(Icons.Default.Close, "Close", tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }

    // Full Stock Image Viewer Dialog
    if (showFullStockImage && task.stockImageUrl.isNotBlank()) {
        Dialog(
            onDismissRequest = { showFullStockImage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
                ZoomableImage(model = task.stockImageUrl, contentDescription = "Item Image", modifier = Modifier.fillMaxSize().padding(16.dp))
                IconButton(onClick = { showFullStockImage = false }, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    Icon(Icons.Default.Close, "Close", tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }

    // Full Barcode Viewer Dialog
    if (showFullBarcode && barcodeBitmap != null && task.barcodeValue != null) {
        BarcodeViewerDialog(barcodeBitmap = barcodeBitmap, barcodeValue = task.barcodeValue, onDismiss = { showFullBarcode = false })
    }
}

@Composable
fun QuickActionButton(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = if (enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
        border = BorderStroke(
            1.dp,
            if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
        ),
        shadowElevation = if (enabled) 2.dp else 0.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Gray.copy(alpha = 0.1f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (enabled) MaterialTheme.colorScheme.primary else Color.Gray,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = AppTextStyles.TitleLabel,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else Color.Gray
                )
                Text(
                    text = subtitle,
                    style = AppTextStyles.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun CoverageRow(title: String, color: Color, subtitle: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = color.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, color.copy(alpha = 0.25f)),
            modifier = Modifier.size(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (color == Color.Gray) Icons.Default.Info else Icons.Default.Check,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column {
            Text(title, style = AppTextStyles.TitleLabel, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = AppTextStyles.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DetailItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label.uppercase(), style = AppTextStyles.TitleLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, style = AppTextStyles.TitleLabel, color = MaterialTheme.colorScheme.onSurface)
    }
}

private fun isMerchantMatch(seller: String?, merchantName: String?): Boolean {
    if (seller.isNullOrBlank() || merchantName.isNullOrBlank()) return false
    val s = seller.trim().lowercase()
    val m = merchantName.trim().lowercase()
    if (s == m) return true
    if (s.contains(m) || m.contains(s)) return true
    val sDomain = MerchantUtils.getMerchantDomain(seller)
    val mDomain = MerchantUtils.getMerchantDomain(merchantName)
    if (sDomain != null && mDomain != null && sDomain.equals(mDomain, ignoreCase = true)) return true
    return false
}

/** "Price Protection Radar -- we're actively monitoring this item at <store>." No deal to show. */
@Composable
private fun RadarMonitoringCard(monitoringMerchantName: String) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Color(0xFF0D9488).copy(alpha = 0.3f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF0D9488).copy(alpha = 0.15f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("📡", fontSize = 15.sp)
                }
            }
            Column {
                Text(
                    text = "PRICE PROTECTION RADAR",
                    color = Color(0xFF0D9488),
                    style = AppTextStyles.TitleLabel,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (monitoringMerchantName.isNotBlank()) {
                        "We're actively monitoring this item for price changes at $monitoringMerchantName."
                    } else {
                        "We're actively monitoring this item for price changes."
                    },
                    style = AppTextStyles.Body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
fun PriceDropBanner(
    priceDropInfo: PriceDropInfo?,
    monitoringMerchantName: String = "",
    currency: String = "USD",
    marketListings: List<PriceDropListing> = emptyList(),
    itemMerchantName: String? = null,
    unitPrice: Double = 0.0,
    onViewDeal: (String) -> Unit,
    onResetMatch: (() -> Unit)? = null
) {
    if (priceDropInfo == null) {
        // Tracking is active but no price check has resolved a listing yet.
        RadarMonitoringCard(monitoringMerchantName)
        return
    }

    val context = LocalContext.current
    val listings = remember(priceDropInfo.listingsJson, marketListings) {
        val parsedFromInfo = PriceDropListing.parseListingsJson(priceDropInfo.listingsJson)
        if (parsedFromInfo.isNotEmpty()) {
            parsedFromInfo
        } else if (marketListings.any { it.seller.isNotEmpty() || it.price > 0 }) {
            marketListings
        } else {
            listOf(PriceDropListing(priceDropInfo.cheaperPrice, priceDropInfo.merchantName, priceDropInfo.shoppingUrl))
        }
    }.take(3)

    val firstListingMatchesMerchant = listings.firstOrNull()?.let { isMerchantMatch(it.seller, itemMerchantName) } == true
    // Single-retailer tracking (see fetchBestMarketPrice server-side) means
    // listings.first() is the current price at the tracked retailer -- this
    // is what decides whether this render is a genuine drop or a "still
    // watching, no change yet" state.
    val hasPriceDrop = listings.firstOrNull()?.let { it.price > 0 && (unitPrice <= 0.0 || it.price < unitPrice) } ?: false
    // Only show a found listing when it's actually cheaper than what the user paid;
    // otherwise just reassure them we're monitoring the store.
    if (!hasPriceDrop) {
        RadarMonitoringCard(monitoringMerchantName)
        return
    }
    // What the user could get back if the same-merchant price drop pans out --
    // never claimed as guaranteed (see isPriceMatchInfoExpanded below): plenty
    // of stores don't auto-refund the difference even inside the return window.
    val amountBack = if (hasPriceDrop && unitPrice > 0.0) {
        listings.firstOrNull()?.let { (unitPrice - it.price).coerceAtLeast(0.0) }
    } else null
    var isOtherDealsExpanded by remember { mutableStateOf(false) }
    var isPriceMatchInfoExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, (if (hasPriceDrop) Color(0xFFFFC107) else Color(0xFF0D9488)).copy(alpha = if (hasPriceDrop) 0.55f else 0.3f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0D9488).copy(alpha = 0.15f),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AttachMoney,
                                contentDescription = null,
                                tint = Color(0xFF0D9488),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = "PRICE PROTECTION RADAR",
                        color = Color(0xFF0D9488),
                        style = AppTextStyles.TitleLabel,
                        letterSpacing = 0.8.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = (if (hasPriceDrop) Color(0xFFFFC107) else Color(0xFF0D9488)).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, (if (hasPriceDrop) Color(0xFFFFC107) else Color(0xFF0D9488)).copy(alpha = 0.25f))
                ) {
                    Text(
                        text = if (!hasPriceDrop) "MONITORING" else if (listings.size > 1) "DEALS FOUND" else "PRICE DROP",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = AppTextStyles.Caption,
                        color = Color(0xFF0D9488),
                        textAlign = TextAlign.Center
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (listings.isNotEmpty()) {
                    val firstListing = listings.first()
                    val merchantLogo = remember(firstListing.seller) { MerchantUtils.getMerchantLogo(context, firstListing.seller) }
                    val isFirstItemMerchantMatch = firstListingMatchesMerchant

                    val cardBgColor = if (isFirstItemMerchantMatch) {
                        Color(0xFF8B5CF6).copy(alpha = 0.18f)
                    } else {
                        Color(0xFF0D9488).copy(alpha = 0.05f)
                    }
                    val cardBorderColor = if (isFirstItemMerchantMatch) {
                        Color(0xFF8B5CF6).copy(alpha = 0.4f)
                    } else {
                        Color(0xFF0D9488).copy(alpha = 0.15f)
                    }
                    val accentColor = if (isFirstItemMerchantMatch) {
                        Color(0xFF7C3AED)
                    } else {
                        Color(0xFF0D9488)
                    }

                    // Render First Listing Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardBgColor,
                        border = BorderStroke(1.dp, cardBorderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(if (isFirstItemMerchantMatch) 16.dp else 14.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isFirstItemMerchantMatch) 10.dp else 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (merchantLogo != null) {
                                        Image(
                                            painter = painterResource(id = merchantLogo),
                                            contentDescription = firstListing.seller,
                                            modifier = Modifier.height(22.dp).widthIn(max = 65.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    } else {
                                        Surface(
                                            color = accentColor.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Storefront,
                                                    contentDescription = null,
                                                    tint = accentColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = firstListing.seller,
                                            style = AppTextStyles.TitleLabel,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = CurrencyFormatter.format(firstListing.price, currency),
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = accentColor
                                        )
                                    }
                                }

                                Button(
                                    onClick = { onViewDeal(firstListing.shopping_url) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentColor,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Text("View Deal ↗", style = AppTextStyles.TitleLabel)
                                }
                            }

                            if (isFirstItemMerchantMatch) {
                                if (hasPriceDrop) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0xFF7C3AED).copy(alpha = 0.12f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.TrendingDown,
                                                    contentDescription = null,
                                                    tint = Color(0xFF7C3AED),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = if (amountBack != null && amountBack > 0.0) {
                                                        "You could get ${CurrencyFormatter.format(amountBack, currency)} back — ${firstListing.seller} dropped the price since you bought this."
                                                    } else {
                                                        "The store where you bought this (${firstListing.seller}) is selling it for cheaper!"
                                                    },
                                                    style = AppTextStyles.Body,
                                                    color = Color(0xFF6D28D9),
                                                    lineHeight = 16.sp
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { isPriceMatchInfoExpanded = !isPriceMatchInfoExpanded }
                                                .padding(horizontal = 4.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Text("ⓘ", fontSize = 11.sp, color = Color(0xFF7C3AED).copy(alpha = 0.75f))
                                            Text(
                                                text = "How to claim this price match",
                                                style = AppTextStyles.TitleLabel,
                                                color = Color(0xFF7C3AED).copy(alpha = 0.85f)
                                            )
                                        }

                                        if (isPriceMatchInfoExpanded) {
                                            Text(
                                                text = "Not every store refunds the difference automatically, even within your return window — ask about a price adjustment first. If they say no, you can buy it now at the new price and return your original purchase with the receipt you already have, which nets the same savings (as long as it's still in stock).",
                                                style = AppTextStyles.Caption,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                lineHeight = 14.sp,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF0D9488).copy(alpha = 0.10f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text("📡", fontSize = 14.sp)
                                            Text(
                                                text = "We're actively monitoring this item for price changes at ${firstListing.seller}.",
                                                style = AppTextStyles.Body,
                                                color = Color(0xFF0D9488),
                                                lineHeight = 16.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Collapsible section for other deals if first listing matches merchant
                    if (firstListingMatchesMerchant && listings.size > 1) {
                        OutlinedButton(
                            onClick = { isOtherDealsExpanded = !isOtherDealsExpanded },
                            modifier = Modifier.fillMaxWidth().height(38.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text(
                                text = if (isOtherDealsExpanded) "Hide other deals ∧" else "Show ${listings.size - 1} other deal${if (listings.size - 1 > 1) "s" else ""} ∨",
                                style = AppTextStyles.TitleLabel
                            )
                        }

                        if (isOtherDealsExpanded) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                                modifier = Modifier.padding(vertical = 2.dp)
                            )

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("💡", fontSize = 12.sp)
                                        Text(
                                            text = "Other Retailers Offering Lower Prices",
                                            style = AppTextStyles.TitleLabel,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = "Check with ${itemMerchantName ?: "where you bought it"} to see if they offer a price match guarantee to refund you the difference.",
                                        style = AppTextStyles.Caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 14.sp
                                    )
                                }
                            }

                            listings.drop(1).forEach { listing ->
                                val merchantLogo = remember(listing.seller) { MerchantUtils.getMerchantLogo(context, listing.seller) }
                                val cardBgColor = Color(0xFF0D9488).copy(alpha = 0.05f)
                                val cardBorderColor = Color(0xFF0D9488).copy(alpha = 0.15f)
                                val accentColor = Color(0xFF0D9488)

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = cardBgColor,
                                    border = BorderStroke(1.dp, cardBorderColor),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            if (merchantLogo != null) {
                                                Image(
                                                    painter = painterResource(id = merchantLogo),
                                                    contentDescription = listing.seller,
                                                    modifier = Modifier.height(20.dp).widthIn(max = 60.dp),
                                                    contentScale = ContentScale.Fit
                                                )
                                            } else {
                                                Surface(
                                                    color = accentColor.copy(alpha = 0.12f),
                                                    shape = RoundedCornerShape(6.dp),
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Default.Storefront, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }

                                            Column {
                                                Text(
                                                    text = listing.seller,
                                                    style = AppTextStyles.TitleLabel,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = CurrencyFormatter.format(listing.price, currency),
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = accentColor
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = { onViewDeal(listing.shopping_url) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = accentColor,
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            modifier = Modifier.height(36.dp)
                                        ) {
                                            Text("View Deal ↗", style = AppTextStyles.TitleLabel)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (!firstListingMatchesMerchant) {
                        // Standard non-matching listings rendering
                        listings.drop(1).forEach { listing ->
                            val merchantLogo = remember(listing.seller) { MerchantUtils.getMerchantLogo(context, listing.seller) }
                            val cardBgColor = Color(0xFF0D9488).copy(alpha = 0.05f)
                            val cardBorderColor = Color(0xFF0D9488).copy(alpha = 0.15f)
                            val accentColor = Color(0xFF0D9488)

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = cardBgColor,
                                border = BorderStroke(1.dp, cardBorderColor),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (merchantLogo != null) {
                                            Image(
                                                painter = painterResource(id = merchantLogo),
                                                contentDescription = listing.seller,
                                                modifier = Modifier.height(20.dp).widthIn(max = 60.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                        } else {
                                            Surface(
                                                color = accentColor.copy(alpha = 0.12f),
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.Storefront, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }

                                        Column {
                                            Text(
                                                text = listing.seller,
                                                style = AppTextStyles.TitleLabel,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = CurrencyFormatter.format(listing.price, currency),
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = accentColor
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = { onViewDeal(listing.shopping_url) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accentColor,
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        modifier = Modifier.height(36.dp)
                                    ) {
                                        Text("View Deal ↗", style = AppTextStyles.TitleLabel)
                                    }
                                }
                            }
                        }
                    }
                }
            }

//            if (onResetMatch != null) {
//                TextButton(
//                    onClick = onResetMatch,
//                    modifier = Modifier.align(Alignment.CenterHorizontally),
//                    contentPadding = PaddingValues(vertical = 0.dp, horizontal = 8.dp)
//                ) {
//                    Icon(
//                        imageVector = Icons.Default.Refresh,
//                        contentDescription = null,
//                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
//                        modifier = Modifier.size(14.dp)
//                    )
//                    Spacer(modifier = Modifier.width(6.dp))
//                    Text(
//                        text = "Incorrect item? Reset price match",
//                        fontSize = 11.sp,
//                        fontWeight = FontWeight.Medium,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
//                    )
//                }
//            }
        }
    }
}

/** Longest a product search can take: the searchProductsWithDataForSeo timeout (150s). */
private const val MAX_PRODUCT_SEARCH_SECONDS = 240

/**
 * "Use a product link" dialog: the user opens the item on the store's website or app, copies its
 * link (Share -> Copy link) and pastes it here. Pre-fills from the clipboard when it holds a link.
 */
@Composable
private fun ProductLinkDialog(
    storeName: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var link by remember {
        mutableStateOf(clipboard.getText()?.text?.takeIf { it.contains("http") }?.trim() ?: "")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Use a product link", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Open this item on ${storeName.ifBlank { "the store" }}'s website or app, tap Share → " +
                        "Copy link, and paste it here. Store links include the exact product name, so we " +
                        "can find the right one. Tip: you can also share a link straight to SnapReturn.",
                    style = AppTextStyles.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text("Product link") },
                    placeholder = { Text("https://…") },
                    singleLine = true,
                    trailingIcon = {
                        TextButton(onClick = {
                            clipboard.getText()?.text?.let { link = it.trim() }
                        }) { Text("Paste") }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(link.trim()) },
                enabled = link.contains("http")
            ) { Text("Find product", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

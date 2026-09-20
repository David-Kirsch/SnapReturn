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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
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
fun PriceDropBanner(
    priceDropInfo: PriceDropInfo,
    currency: String = "USD",
    marketListings: List<PriceDropListing> = emptyList(),
    itemMerchantName: String? = null,
    unitPrice: Double = 0.0,
    onViewDeal: (String) -> Unit,
    onResetMatch: (() -> Unit)? = null
) {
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
    var isOtherDealsExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Color(0xFFFFC107).copy(alpha = 0.55f)),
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
                            Text("💰", fontSize = 14.sp)
                        }
                    }
                    Text(
                        text = "PRICE PROTECTION RADAR",
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0D9488),
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFFFFC107).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color(0xFFFFC107).copy(alpha = 0.25f))
                ) {
                    Text(
                        text = if (listings.size > 1) "DEALS FOUND" else "PRICE DROP",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0D9488)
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
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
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
                                    Text("View Deal ↗", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (isFirstItemMerchantMatch && (unitPrice <= 0.0 || firstListing.price < unitPrice)) {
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
                                        Text("🎉", fontSize = 14.sp)
                                        Text(
                                            text = "The store where you bought this (${firstListing.seller}) is selling it for cheaper!",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF6D28D9),
                                            lineHeight = 16.sp
                                        )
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
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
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
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = "Check with ${itemMerchantName ?: "where you bought it"} to see if they offer a price match guarantee to refund you the difference.",
                                        fontSize = 10.sp,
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
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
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
                                            Text("View Deal ↗", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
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
                                        Text("View Deal ↗", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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

package com.davidkirsch.snapreturn.presentation.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.presentation.ui.components.*
import com.davidkirsch.snapreturn.presentation.ui.utils.MerchantUtils
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.HomeViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SettingsViewModel
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import com.davidkirsch.snapreturn.presentation.utils.horizontalFadingEdges
import com.davidkirsch.snapreturn.presentation.utils.horizontalScrollbar
import com.davidkirsch.snapreturn.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class ShoppingTip(
    val title: String,
    val description: String
)

val WEEKLY_SHOPPING_TIPS = listOf(
    ShoppingTip("Return Window Reminders", "Most major retailers like Target and Amazon offer a 30-day return window, but warehouse clubs like Costco extend theirs up to 90 days."),
    ShoppingTip("Receipt Management", "Snap a photo of your receipt immediately after purchase to protect yourself against faded ink and lost paper slips."),
    ShoppingTip("Restocking Fees", "Always check return policies before buying high-ticket electronics; some stores charge up to a 15% restocking fee on opened items."),
    ShoppingTip("Price Protection", "Many credit cards offer price protection, refunding you the difference if an item you bought drops in price within 30 to 60 days."),
    ShoppingTip("Holiday Return Extensions", "Retailers typically start extending their holiday return windows in early November, often giving you until late January to make returns."),
    ShoppingTip("Gift Receipts", "Always ask for a gift receipt when buying items for others so they get the full return window instead of relying on your purchase date."),
    ShoppingTip("Store Credit Traps", "Returning an item without a receipt usually means you'll only get store credit at the item's lowest historical markdown price."),
    ShoppingTip("Warranty Registration", "Registering your high-end appliances or electronics online right after purchase often gives you bonus months of manufacturer support."),
    ShoppingTip("Open-Box Disclaimers", "Buying open-box items from major electronics retailers usually shortens or completely voids the standard manufacturer warranty."),
    ShoppingTip("Receipt Storage Legibility", "Thermal receipt paper fades quickly in heat and sunlight; digital backups guarantee your return barcode remains readable."),
    ShoppingTip("Final Sale Exceptions", "Items marked as clearance or final sale can rarely be returned, even if they are completely unopened."),
    ShoppingTip("Cross-Border Returns", "Purchasing items while traveling internationally can complicate returns, as stores often require you to process them in the original country of purchase."),
    ShoppingTip("Original Packaging Requirements", "Many electronics and appliance retailers require original boxes and all accessories to process a return without penalty fees."),
    ShoppingTip("Store Membership Perks", "Retail loyalty programs often extend your standard return window by an extra 30 to 60 days automatically."),
    ShoppingTip("Tag Attachment Rules", "Leaving clothing tags attached is often mandatory for a full refund; removing them can trigger store return rejections."),
    ShoppingTip("Online Order Return Shipping", "Some online-only retailers deduct return shipping costs directly from your refund unless you drop items off in-store."),
    ShoppingTip("Return Window Resets", "Exchanging an item for a different size or color usually resets your return window from the exchange date rather than the original purchase."),
    ShoppingTip("Debit vs. Credit Card Protections", "Paying with a debit card rarely offers the built-in purchase protection or extended warranties that come standard with credit cards."),
    ShoppingTip("Restocking Fee Thresholds", "Some luxury and appliance stores waive restocking fees if the product packaging has never been unsealed."),
    ShoppingTip("Store App Receipts", "Scanning your store loyalty app barcode at checkout automatically stores a digital receipt in their system, eliminating the need to keep paper slips."),
    ShoppingTip("Price Match Guarantees", "Many major retailers will match lower online prices within 14 days of purchase if you bring proof to customer service."),
    ShoppingTip("Return Window Grace Periods", "If a return deadline falls on a Sunday or holiday when the store is closed, most customer service desks will honor the return on the following business day."),
    ShoppingTip("Restocking Fee Exclusions", "Defective or damaged items are legally exempt from store restocking fees, regardless of the retailer's standard policy."),
    ShoppingTip("Mail-In Return Timelines", "When mailing back an online return, the window usually requires the package to be postmarked by the deadline, not necessarily delivered back to the warehouse by then.")
)

@Composable
fun TipOfTheWeekCard(
    firstLaunchEpochDay: Long,
    modifier: Modifier = Modifier,
    currentDate: LocalDate = LocalDate.now()
) {
    val weeksElapsed = (ChronoUnit.WEEKS.between(
        LocalDate.ofEpochDay(firstLaunchEpochDay),
        currentDate
    ).toInt()).coerceAtLeast(0)

    val currentTip = WEEKLY_SHOPPING_TIPS[weeksElapsed % WEEKLY_SHOPPING_TIPS.size]

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        modifier = Modifier.size(32.dp),
                        shape = CircleShape,
                        color = Color(0xFFF59E0B).copy(alpha = 0.15f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("💡", fontSize = 16.sp)
                        }
                    }
                    Text(
                        text = "Tip of the Week",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "UPDATES WEEKLY",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = currentTip.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = currentTip.description,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

package com.davidkirsch.snapreturn.presentation.ui.components

import android.app.Activity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.android.billingclient.api.BillingClient
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.presentation.ui.utils.BillingUtils
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

// The offer id itself lives on BillingUtils.HOLIDAY_OFFER_ID -- it needs to be known there too,
// so parseSubscriptionOffer (the *regular* subscribe paywall's resolution path) can exclude it
// and never apply this discount outside the Black Friday window. See that constant's doc for
// why. Create the matching "Developer determined" offer on the PRO annual base plan in Play
// Console using offer id "black-friday-offer" before this dialog can show a real discounted
// price -- until it exists, BillingUtils.findPromoOffer returns null and this dialog dismisses
// itself quietly instead of showing a broken/empty promo.

// A festive palette distinct from the app's everyday teal branding and from
// ScanMilestoneOfferDialog's colors, so the two full-screen promos read as visually different
// moments even though they share the same structure.
private val HolidayDeepRed = Color(0xFF3D0C0C)
private val HolidayBlack = Color(0xFF0B0B0F)
private val HolidayGold = Color(0xFFE6C069)
private val HolidayGreen = Color(0xFF1B4D3E)

/**
 * A full-screen, festive "Black Friday / Cyber Monday" promo, shown to any free-tier user
 * during the calendar window computed by HomeScreen's `blackFridayWeekWindow` (the day after
 * Thanksgiving through Cyber Monday), at most once per day (see
 * [com.davidkirsch.snapreturn.data.local.PreferenceManager.holidayOfferLastShownEpochDay]).
 * Unlike [ScanMilestoneOfferDialog], there's no scan-count requirement -- this is a calendar
 * event open to every free user, not an engagement milestone.
 *
 * The countdown here is a *real* deadline -- it counts down to the actual end of [windowEnd]
 * (Cyber Monday, end of day in the device's local time zone), not a cosmetic fixed timer -- since
 * the urgency is genuine: the underlying Play Console offer is expected to actually stop being
 * relevant once the sale window closes.
 */
@Composable
fun HolidayOfferDialog(
    onDismiss: () -> Unit,
    billingRepository: BillingRepository,
    activity: Activity,
    windowEnd: LocalDate,
    analyticsManager: AnalyticsManager = hiltViewModel<com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel>().analyticsManager
) {
    val products by billingRepository.products.collectAsState()
    val subscriptionProducts = remember(products) {
        products.filter { it.productType == BillingClient.ProductType.SUBS }
    }

    var isLoading by remember { mutableStateOf(subscriptionProducts.isEmpty()) }

    LaunchedEffect(Unit) {
        billingRepository.startConnection()
        analyticsManager.logEvent("holiday_offer_shown")
    }

    LaunchedEffect(subscriptionProducts) {
        if (subscriptionProducts.isNotEmpty()) {
            isLoading = false
        } else {
            // Same grace window PaywallBottomSheet gives Google Play to return products.
            delay(2000)
            isLoading = false
        }
    }

    // Prefer the PRO annual plan (this offer is meant to convert free users straight to Pro);
    // fall back to any annual plan if the naming ever changes.
    val targetProduct = remember(subscriptionProducts) {
        subscriptionProducts.firstOrNull { it.productId.contains("pro") && it.productId.contains("annual") }
            ?: subscriptionProducts.firstOrNull { it.productId.contains("annual") }
    }
    val promoOffer = remember(targetProduct) {
        targetProduct?.let { BillingUtils.findPromoOffer(it, BillingUtils.HOLIDAY_OFFER_ID) }
    }

    // No real offer to show (not configured in Play Console yet, or this user isn't eligible for
    // it) -- rather than showing an empty/broken promo, quietly get out of the way.
    LaunchedEffect(isLoading, promoOffer) {
        if (!isLoading && promoOffer == null) {
            onDismiss()
        }
    }

    if (isLoading || promoOffer == null || targetProduct == null) {
        return
    }

    val windowEndMillis = remember(windowEnd) {
        windowEnd.atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    var remainingMillis by remember { mutableStateOf((windowEndMillis - System.currentTimeMillis()).coerceAtLeast(0L)) }
    LaunchedEffect(windowEndMillis) {
        while (remainingMillis > 0) {
            delay(1000L)
            remainingMillis = (windowEndMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        }
        // The sale window itself has ended -- close the offer instead of leaving a 00:00:00:00
        // countdown on screen.
        analyticsManager.logEvent("holiday_offer_expired")
        onDismiss()
    }
    val countdownParts = remember(remainingMillis) {
        val totalSeconds = remainingMillis / 1000
        val days = totalSeconds / 86400
        val hours = (totalSeconds % 86400) / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        listOf(
            "%02d".format(days) to "DAYS",
            "%02d".format(hours) to "HRS",
            "%02d".format(minutes) to "MIN",
            "%02d".format(seconds) to "SEC"
        )
    }

    val displayFirstName = remember {
        FirebaseAuth.getInstance().currentUser?.displayName
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.substringBefore(" ")
    }

    // A single shared pulse drives the discount badge's scale, the hero icon's scale, and the
    // countdown card's glowing border.
    val infiniteTransition = rememberInfiniteTransition(label = "holidayPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val discountScale = 1f + pulse * 0.05f
    val iconScale = 1f + pulse * 0.08f
    val countdownBorderAlpha = 0.35f + pulse * 0.5f

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(HolidayBlack, HolidayDeepRed, HolidayBlack)
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .systemBarsPadding()
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Eyebrow badge
                Surface(
                    shape = RoundedCornerShape(50),
                    color = HolidayGold.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, HolidayGold.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "❄️ BLACK FRIDAY SALE",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = HolidayGold,
                        letterSpacing = 1.4.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Hero icon -- glowing ring behind a pulsing gift badge.
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(140.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(HolidayGold.copy(alpha = 0.30f), Color.Transparent)
                                )
                            )
                    )
                    Surface(
                        shape = CircleShape,
                        color = HolidayGreen.copy(alpha = 0.35f),
                        border = BorderStroke(1.5.dp, HolidayGold.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .size(88.dp)
                            .scale(iconScale)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("🎁", fontSize = 42.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = if (displayFirstName != null) "$displayFirstName, our biggest sale is here" else "Our biggest sale is here",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    lineHeight = 34.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "For Black Friday week only -- get Pro at our best price of the year.",
                    fontSize = 15.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Spacer(modifier = Modifier.height(28.dp))

                // The centerpiece: an oversized, glowing, gently pulsing discount percentage.
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(HolidayGold.copy(alpha = 0.25f), Color.Transparent)
                                )
                            )
                    )
                    Text(
                        text = "${promoOffer.discountPercent}% OFF",
                        fontSize = 68.sp,
                        fontWeight = FontWeight.Black,
                        color = HolidayGold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.scale(discountScale)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = promoOffer.originalFormattedPrice,
                        fontSize = 17.sp,
                        color = Color.White.copy(alpha = 0.6f),
                        textDecoration = TextDecoration.LineThrough
                    )
                    Text(
                        text = "${promoOffer.discountedFormattedPrice} / ${promoOffer.billingPeriodLabel}",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                // A real deadline -- counts down to the actual end of the sale window (Cyber
                // Monday, end of day), not a cosmetic fixed timer.
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.32f),
                    border = BorderStroke(1.5.dp, HolidayGold.copy(alpha = countdownBorderAlpha)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "🎄 SALE ENDS IN",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = HolidayGold,
                            letterSpacing = 1.5.sp
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            countdownParts.forEach { (value, label) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = value,
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.Black,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color.White
                                    )
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White.copy(alpha = 0.6f),
                                        letterSpacing = 1.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                Button(
                    onClick = {
                        analyticsManager.logSubscriptionOptionClicked(targetProduct.productId)
                        billingRepository.launchBillingFlow(activity, targetProduct, offerToken = promoOffer.offerToken)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(18.dp),
                            spotColor = HolidayGold
                        ),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HolidayGold,
                        contentColor = HolidayBlack
                    )
                ) {
                    Text(
                        text = "Get Holiday Deal",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                TextButton(onClick = {
                    analyticsManager.logEvent("holiday_offer_dismissed")
                    onDismiss()
                }) {
                    Text(
                        text = "Maybe later",
                        color = Color.White.copy(alpha = 0.7f),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Secure checkout via Google Play. Cancel anytime.",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center
                )
            }

            IconButton(
                onClick = {
                    analyticsManager.logEvent("holiday_offer_dismissed")
                    onDismiss()
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .systemBarsPadding()
                    .padding(8.dp)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

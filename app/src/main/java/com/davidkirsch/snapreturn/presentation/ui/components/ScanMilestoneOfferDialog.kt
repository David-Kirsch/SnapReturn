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
import com.davidkirsch.snapreturn.ui.theme.DarkTeal
import com.davidkirsch.snapreturn.ui.theme.MintAccent
import com.davidkirsch.snapreturn.ui.theme.TealPrimary
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay

// The offer id itself lives on BillingUtils.SCAN_MILESTONE_OFFER_ID -- it needs to be known
// there too, so parseSubscriptionOffer (the *regular* subscribe paywall's resolution path) can
// exclude it and never apply this discount to someone who didn't earn it. See that constant's
// doc for why. Create the matching "Developer determined" offer on the PRO annual base plan in
// Play Console before this dialog can show a real discounted price -- until it exists,
// BillingUtils.findPromoOffer returns null and this dialog dismisses itself quietly instead of
// showing a broken/empty promo.

private const val COUNTDOWN_SECONDS = 5 * 60

/**
 * A full-screen, high-urgency "you've got items to track, subscribe now and save" promo, shown
 * after the user crosses an active-item-count milestone while still on the free tier (see the
 * ON_RESUME check in HomeScreen's checkPromotionalOffers, gated by
 * SCAN_MILESTONE_OFFER_ITEM_COUNT_THRESHOLD currently-active items and
 * [com.davidkirsch.snapreturn.data.local.PreferenceManager.scanMilestoneOfferLastShownEpochDay]).
 *
 * Deliberately more dramatic than the rest of the app's UI -- full-bleed gradient, oversized
 * discount and countdown, pulsing glow -- since this is a rare, high-stakes moment meant to
 * convert, not an everyday screen. Colors are still SnapReturn's own (DarkTeal/TealPrimary/
 * MintAccent) rather than a copy of any third-party reference. The countdown is a real deadline
 * for the dialog itself -- once it reaches zero this dialog dismisses itself (see the
 * COUNTDOWN_SECONDS LaunchedEffect) -- but not for the discount on Play's side: the promo offer
 * doesn't actually expire in Play Console when the countdown hits zero, so a user who reopens
 * this dialog later (next milestone check) still sees the same offer with a fresh countdown.
 */
@Composable
fun ScanMilestoneOfferDialog(
    onDismiss: () -> Unit,
    billingRepository: BillingRepository,
    activity: Activity,
    analyticsManager: AnalyticsManager = hiltViewModel<com.davidkirsch.snapreturn.presentation.ui.viewmodel.BillingViewModel>().analyticsManager
) {
    val products by billingRepository.products.collectAsState()
    val subscriptionProducts = remember(products) {
        products.filter { it.productType == BillingClient.ProductType.SUBS }
    }

    var isLoading by remember { mutableStateOf(subscriptionProducts.isEmpty()) }

    LaunchedEffect(Unit) {
        billingRepository.startConnection()
        analyticsManager.logEvent("scan_milestone_offer_shown")
    }

    LaunchedEffect(subscriptionProducts) {
        if (subscriptionProducts.isNotEmpty()) {
            isLoading = false
        } else {
            // Same grace window PaywallBottomSheet gives Google Play to return products.
            delay(2000)
            isLoading = false
        }
        android.util.Log.d(
            "ScanMilestoneOffer",
            "products loaded: ${subscriptionProducts.map { it.productId }}"
        )
    }

    // Prefer the PRO annual plan (this offer is meant to convert free users straight to Pro);
    // fall back to any annual plan if the naming ever changes.
    val targetProduct = remember(subscriptionProducts) {
        subscriptionProducts.firstOrNull { it.productId.contains("pro") && it.productId.contains("annual") }
            ?: subscriptionProducts.firstOrNull { it.productId.contains("annual") }
    }
    val promoOffer = remember(targetProduct) {
        targetProduct?.let { BillingUtils.findPromoOffer(it, BillingUtils.SCAN_MILESTONE_OFFER_ID) }
    }

    // No real offer to show (not configured in Play Console yet, or this user isn't eligible for
    // it) -- rather than showing an empty/broken promo, quietly get out of the way.
    LaunchedEffect(isLoading, promoOffer) {
        if (!isLoading) {
            android.util.Log.d(
                "ScanMilestoneOffer",
                "isLoading=false targetProduct=${targetProduct?.productId} promoOffer=$promoOffer"
            )
        }
        if (!isLoading && promoOffer == null) {
            onDismiss()
        }
    }

    if (isLoading || promoOffer == null || targetProduct == null) {
        return
    }

    var remainingSeconds by remember { mutableStateOf(COUNTDOWN_SECONDS) }
    LaunchedEffect(Unit) {
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds -= 1
        }
        // Timer hit zero -- close the offer instead of looping back to the full time.
        analyticsManager.logEvent("scan_milestone_offer_expired")
        onDismiss()
    }
    val countdownLabel = remember(remainingSeconds) {
        val minutes = remainingSeconds / 60
        val seconds = remainingSeconds % 60
        "%02d:%02d".format(minutes, seconds)
    }

    val displayFirstName = remember {
        FirebaseAuth.getInstance().currentUser?.displayName
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.substringBefore(" ")
    }

    // A single shared pulse drives the discount badge's scale, the hero icon's scale, and the
    // countdown card's glowing border -- keeps the "flashy" motion consistent instead of several
    // independently-timed animations fighting for attention.
    val infiniteTransition = rememberInfiniteTransition(label = "scanMilestonePulse")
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
                        listOf(TealPrimary, DarkTeal, Color(0xFF081C1F))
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
                    color = MintAccent.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "⚡ LIMITED-TIME OFFER",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MintAccent,
                        letterSpacing = 1.4.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Hero icon -- glowing ring behind a pulsing circle badge.
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(140.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(MintAccent.copy(alpha = 0.30f), Color.Transparent)
                                )
                            )
                    )
                    Surface(
                        shape = CircleShape,
                        color = MintAccent.copy(alpha = 0.22f),
                        border = BorderStroke(1.5.dp, MintAccent.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .size(88.dp)
                            .scale(iconScale)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("⏰", fontSize = 42.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = if (displayFirstName != null) "$displayFirstName, you've earned this" else "You've earned this",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    lineHeight = 36.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "You've been putting SnapReturn to work -- subscribe now and save big on Pro.",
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
                                    listOf(MintAccent.copy(alpha = 0.25f), Color.Transparent)
                                )
                            )
                    )
                    Text(
                        text = "${promoOffer.discountPercent}% OFF",
                        fontSize = 68.sp,
                        fontWeight = FontWeight.Black,
                        color = MintAccent,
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

                // Big, hard-to-miss countdown -- a real deadline for this dialog (see class
                // doc), sized and styled so the user actually notices it ticking down.
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.28f),
                    border = BorderStroke(1.5.dp, MintAccent.copy(alpha = countdownBorderAlpha)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "⏳ OFFER EXPIRES IN",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MintAccent,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            text = countdownLabel,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            fontFamily = FontFamily.Monospace
                        )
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
                            spotColor = MintAccent
                        ),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintAccent,
                        contentColor = Color(0xFF06201F)
                    )
                ) {
                    Text(
                        text = "Get Offer Now",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                TextButton(onClick = {
                    analyticsManager.logEvent("scan_milestone_offer_dismissed")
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
                    analyticsManager.logEvent("scan_milestone_offer_dismissed")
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

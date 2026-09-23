package com.davidkirsch.snapreturn.presentation.ui.utils

import com.android.billingclient.api.ProductDetails

data class SubscriptionOfferInfo(
    val title: String,
    val subtitle: String,
    val ctaText: String,
    val formattedPrice: String,
    val offerToken: String
)

/**
 * A discounted, limited-audience promotional offer (e.g. the scan-milestone
 * offer) distinct from [SubscriptionOfferInfo]'s trial/base-plan parsing --
 * carries both the regular and discounted price so a promo screen can render
 * a strikethrough comparison instead of just a single price. [discountedPriceMicros]
 * is the raw, comparable form of [discountedFormattedPrice] -- used by HomeScreen to decide
 * which of two simultaneously-eligible promotional offers is actually the better deal, since
 * formatted price strings can't be compared directly.
 */
data class PromoOfferInfo(
    val offerToken: String,
    val originalFormattedPrice: String,
    val discountedFormattedPrice: String,
    val discountedPriceMicros: Long,
    val discountPercent: Int,
    val billingPeriodLabel: String
)

object BillingUtils {

    /**
     * The Play Console offer id for the scan-milestone promo (see ScanMilestoneOfferDialog).
     * It's "Developer determined" eligibility, which means Play hands it back to every user
     * unconditionally -- our own trigger logic (scan count + tier + daily gate) is the only
     * thing deciding who actually sees it. That makes it critical that [parseSubscriptionOffer]
     * -- the resolution path used by the *regular* subscribe paywall -- never picks this offer
     * up on its own; see [GATED_PROMOTIONAL_OFFER_IDS].
     */
    const val SCAN_MILESTONE_OFFER_ID = "scan-milestone-offer"

    /**
     * The Play Console offer id for the Black Friday / Cyber Monday promo (see
     * HolidayOfferDialog). Like [SCAN_MILESTONE_OFFER_ID], this should be "Developer determined"
     * eligibility -- Play hands it back unconditionally, so our own trigger logic (calendar
     * window + FREE tier + daily gate, see HomeScreen's checkHolidayOffer) is what actually
     * decides who sees it. Also excluded from [parseSubscriptionOffer]'s normal resolution via
     * [GATED_PROMOTIONAL_OFFER_IDS] for the same reason.
     */
    const val HOLIDAY_OFFER_ID = "black-friday-offer"

    /**
     * Promotional offer ids that must only ever be applied via their own explicit flow (e.g.
     * [findPromoOffer] + ScanMilestoneOfferDialog's "Get Offer Now" button), never picked up
     * automatically by [parseSubscriptionOffer]'s normal trial/base-plan resolution. Without
     * this exclusion, a "Developer determined" offer like [SCAN_MILESTONE_OFFER_ID] -- which
     * Play returns for every user regardless of whether they earned it -- could end up as the
     * `offers.firstOrNull()` fallback in the everyday subscribe paywall depending on list order,
     * letting anyone get the discount without ever seeing the milestone dialog.
     */
    private val GATED_PROMOTIONAL_OFFER_IDS = setOf(SCAN_MILESTONE_OFFER_ID, HOLIDAY_OFFER_ID)

    /**
     * Parses ProductDetails to find the best eligible offer -- a free trial, or any other
     * multi-phase introductory offer (e.g. "50% off your first year"), whichever is present.
     * Returns null if no subscription offer details are found.
     *
     * A multi-phase offer (pricingPhaseList.size > 1) means an introductory phase followed by a
     * different ongoing price -- that's true whether the intro phase is free (a trial) or simply
     * discounted, so both are handled the same way here: the intro phase's price is what's shown
     * as this offer's headline price, and the final (ongoing) phase becomes the "then $X/period"
     * subtitle. A single-phase offer has no introductory pricing at all -- just a flat recurring
     * price -- and falls through to the plain base-plan branch below.
     *
     * @param ignoreTrial If true, skips any introductory offer (trial or paid) and returns the
     * plain base plan (useful for upgrades/downgrades, or for computing the real ongoing price
     * independent of whatever promo happens to be active -- see [calculateAnnualSavingsPercent]).
     */
    fun parseSubscriptionOffer(productDetails: ProductDetails, ignoreTrial: Boolean = false): SubscriptionOfferInfo? {
        val offers = (productDetails.subscriptionOfferDetails ?: return null)
            .filterNot { it.offerId in GATED_PROMOTIONAL_OFFER_IDS }
        if (offers.isEmpty()) return null
        val isAnnual = productDetails.productId.contains("annual")

        // Find an offer with an introductory phase (free trial OR a paid discount) ahead of its
        // ongoing price. Prioritize the specific offer ID "annual-free-trial" if it's the annual
        // plan; otherwise take the first offer with more than one pricing phase.
        val introOffer = if (ignoreTrial) null else {
            offers.find { it.offerId == "annual-free-trial" }
                ?: offers.find { offer -> offer.pricingPhases.pricingPhaseList.size > 1 }
        }

        android.util.Log.d("BillingUtils", "Parsing product: ${productDetails.productId}")
        return if (introOffer != null) {
            val introPhase = introOffer.pricingPhases.pricingPhaseList.first()
            val recurringPhase = introOffer.pricingPhases.pricingPhaseList.last()
            val isFreeTrial = introPhase.priceAmountMicros == 0L
            android.util.Log.d(
                "BillingUtils",
                "  Selected intro offer: ${introOffer.offerId} (freeTrial=$isFreeTrial)"
            )

            if (isFreeTrial) {
                val duration = parseIso8601Duration(introPhase.billingPeriod)
                SubscriptionOfferInfo(
                    title = "$duration Free",
                    subtitle = "then ${recurringPhase.formattedPrice}/${if (isAnnual) "yr" else "mo"}",
                    ctaText = "Start Free Trial",
                    formattedPrice = "Free",
                    offerToken = introOffer.offerToken
                )
            } else {
                // A paid introductory/discounted phase -- show its price as the headline, same
                // as a plain base plan would, but with a "then $X/period" subtitle instead of
                // "Best Value"/"Flexible" so the user can see what it reverts to.
                SubscriptionOfferInfo(
                    title = if (isAnnual) "Yearly" else "Monthly",
                    subtitle = "then ${recurringPhase.formattedPrice}/${if (isAnnual) "yr" else "mo"}",
                    ctaText = if (isAnnual) "Subscribe Annually" else "Subscribe Monthly",
                    formattedPrice = introPhase.formattedPrice,
                    offerToken = introOffer.offerToken
                )
            }
        } else {
            android.util.Log.d("BillingUtils", "  No trial offer found, selecting base plan")
            // No trial, use the base plan (usually the first offer or the one with one phase)
            val baseOffer = offers.firstOrNull() ?: return null
            val recurringPhase = baseOffer.pricingPhases.pricingPhaseList.last()
            
            SubscriptionOfferInfo(
                title = if (isAnnual) "Yearly" else "Monthly",
                subtitle = if (isAnnual) "Best Value" else "Flexible",
                ctaText = if (isAnnual) "Subscribe Annually" else "Subscribe Monthly",
                formattedPrice = recurringPhase.formattedPrice,
                offerToken = baseOffer.offerToken
            )
        }
    }

    /**
     * Converts ISO 8601 duration strings (e.g., "P7D", "P1W") to human readable strings.
     */
    fun parseIso8601Duration(duration: String): String {
        val regex = Regex("P(\\d+)([DWMY])")
        val match = regex.find(duration) ?: return duration
        val (count, unit) = match.destructured
        val countInt = count.toIntOrNull() ?: return duration
        
        return when (unit) {
            "D" -> if (countInt % 7 == 0) {
                val weeks = countInt / 7
                if (weeks == 1) "1 week" else "$weeks weeks"
            } else {
                if (countInt == 1) "1 day" else "$countInt days"
            }
            "W" -> if (countInt == 1) "1 week" else "$countInt weeks"
            "M" -> if (countInt == 1) "1 month" else "$countInt months"
            "Y" -> if (countInt == 1) "1 year" else "$countInt years"
            else -> duration
        }
    }

    /**
     * Looks up a specific promotional offer by [offerId] (an offer you create
     * against this product's base plan in Play Console, with the eligibility
     * rule of your choosing -- "new customer acquisition" is the simplest,
     * since Play then only returns this offer in [ProductDetails] for users who
     * actually qualify, and this function returns null for anyone it doesn't).
     *
     * The "original" price shown alongside the discount comes from this same
     * product's plain base-plan entry (the one with a null offerId) rather than
     * a hardcoded value, so it can never drift from what Play will actually
     * charge once the promo period ends.
     */
    fun findPromoOffer(productDetails: ProductDetails, offerId: String): PromoOfferInfo? {
        val offers = productDetails.subscriptionOfferDetails
        if (offers.isNullOrEmpty()) {
            android.util.Log.d(
                "BillingUtils",
                "findPromoOffer(${productDetails.productId}, $offerId): no subscriptionOfferDetails at all"
            )
            return null
        }
        android.util.Log.d(
            "BillingUtils",
            "findPromoOffer(${productDetails.productId}, $offerId): offers seen = ${offers.map { it.offerId }}"
        )
        val isAnnual = productDetails.productId.contains("annual")

        val promoOffer = offers.find { it.offerId == offerId } ?: return null

        val discountedPhase = promoOffer.pricingPhases.pricingPhaseList.firstOrNull()
            ?: return null

        // The "regular" price to show struck through. Prefer the bare base-plan entry Play
        // returns alongside offers (offerId == null) -- but don't hard-require it, since not
        // every account/config is guaranteed to get that entry back. Fall back to the
        // highest-priced phase found on any OTHER offer for this product (e.g. a free-trial
        // offer's own final phase reverts to the same recurring base price once the trial ends),
        // so a promo can still render even when no bare base-plan entry comes back.
        val regularPhase = (
            offers.find { it.offerId == null }?.pricingPhases?.pricingPhaseList?.lastOrNull()
                ?.takeIf { it.priceAmountMicros > 0L }
            ?: offers.filter { it.offerId != offerId }
                .flatMap { it.pricingPhases.pricingPhaseList }
                .filter { it.priceAmountMicros > 0L }
                .maxByOrNull { it.priceAmountMicros }
            ) ?: return null

        val discountPercent = (100 -
            (discountedPhase.priceAmountMicros * 100 / regularPhase.priceAmountMicros))
            .toInt().coerceIn(0, 100)

        return PromoOfferInfo(
            offerToken = promoOffer.offerToken,
            originalFormattedPrice = regularPhase.formattedPrice,
            discountedFormattedPrice = discountedPhase.formattedPrice,
            discountedPriceMicros = discountedPhase.priceAmountMicros,
            discountPercent = discountPercent,
            billingPeriodLabel = if (isAnnual) "year" else "month"
        )
    }

    /**
     * The real percentage saved by choosing [annualProduct] over paying [monthlyProduct]'s price
     * 12 times a year -- computed from each product's actual Play Store base-plan price (never
     * hardcoded), so it can never drift out of sync with whatever prices are actually configured
     * in Play Console. Returns null (rather than a guessed or stale figure) whenever either
     * product hasn't loaded yet or its price can't be resolved, so callers can simply hide the
     * "Save X%" badge instead of showing something wrong.
     *
     * Deliberately compares the *ongoing* (non-promotional) price of each plan -- an active
     * intro offer on one plan but not the other would otherwise make the comparison meaningless
     * (e.g. a free first month on monthly making annual look like a worse deal than it really is)
     * -- see [regularPriceMicros].
     */
    fun calculateAnnualSavingsPercent(
        monthlyProduct: ProductDetails?,
        annualProduct: ProductDetails?
    ): Int? {
        val monthlyMicros = regularPriceMicros(monthlyProduct) ?: return null
        val annualMicros = regularPriceMicros(annualProduct) ?: return null
        if (monthlyMicros <= 0L) return null

        val costOfMonthlyOverAYear = monthlyMicros * 12
        if (costOfMonthlyOverAYear <= 0L) return null

        return (100 - (annualMicros * 100 / costOfMonthlyOverAYear))
            .toInt().coerceIn(0, 99)
    }

    /**
     * The ongoing (non-promotional, non-trial) recurring price for a product, in micros --
     * mirrors [findPromoOffer]'s regularPhase resolution: prefer the plain base-plan entry
     * (offerId == null)'s final phase, falling back to the highest-priced phase across any other
     * non-gated offer when that bare entry isn't present. Returns null if the product hasn't
     * loaded or has no usable price yet.
     */
    private fun regularPriceMicros(productDetails: ProductDetails?): Long? {
        val offers = productDetails?.subscriptionOfferDetails
            ?.filterNot { it.offerId in GATED_PROMOTIONAL_OFFER_IDS }
        if (offers.isNullOrEmpty()) return null

        return offers.find { it.offerId == null }
            ?.pricingPhases?.pricingPhaseList?.lastOrNull()
            ?.takeIf { it.priceAmountMicros > 0L }
            ?.priceAmountMicros
            ?: offers.flatMap { it.pricingPhases.pricingPhaseList }
                .filter { it.priceAmountMicros > 0L }
                .maxByOrNull { it.priceAmountMicros }
                ?.priceAmountMicros
    }
}

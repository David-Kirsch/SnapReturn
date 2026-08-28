package com.davidkirsch.snapreturn.presentation.ui.utils

import com.android.billingclient.api.ProductDetails

data class SubscriptionOfferInfo(
    val title: String,
    val subtitle: String,
    val ctaText: String,
    val formattedPrice: String,
    val offerToken: String
)

object BillingUtils {

    /**
     * Parses ProductDetails to find the best eligible offer (e.g., free trial if available).
     * Returns null if no subscription offer details are found.
     * 
     * @param ignoreTrial If true, skips trial offers and returns the base plan (useful for upgrades/downgrades).
     */
    fun parseSubscriptionOffer(productDetails: ProductDetails, ignoreTrial: Boolean = false): SubscriptionOfferInfo? {
        val offers = productDetails.subscriptionOfferDetails ?: return null
        val isAnnual = productDetails.productId.contains("annual")
        
        // Find an offer with a free trial (price amount micros = 0)
        // Prioritize the specific offer ID "annual-free-trial" if it's the annual plan
        val trialOffer = if (ignoreTrial) null else {
            offers.find { it.offerId == "annual-free-trial" }
                ?: offers.find { offer ->
                    offer.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L }
                }
        }

        android.util.Log.d("BillingUtils", "Parsing product: ${productDetails.productId}")
        return if (trialOffer != null) {
            android.util.Log.d("BillingUtils", "  Selected trial offer: ${trialOffer.offerId}")
            val trialPhase = trialOffer.pricingPhases.pricingPhaseList.first { it.priceAmountMicros == 0L }
            val recurringPhase = trialOffer.pricingPhases.pricingPhaseList.last()
            
            val duration = parseIso8601Duration(trialPhase.billingPeriod)
            
            SubscriptionOfferInfo(
                title = "$duration Free",
                subtitle = "then ${recurringPhase.formattedPrice}/${if (isAnnual) "yr" else "mo"}",
                ctaText = "Start Free Trial",
                formattedPrice = "Free",
                offerToken = trialOffer.offerToken
            )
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
}

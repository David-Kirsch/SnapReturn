package com.davidkirsch.snapreturn.data.model

import com.squareup.moshi.JsonClass

/**
 * Curated (not live-looked-up) credit card benefit terms for extended
 * warranty, purchase protection and price protection, bundled as
 * app/src/main/assets/card_network_benefits.json.
 *
 * This mirrors [StorePolicy]'s pattern: a small, stable, hand-verified
 * dataset that changes only with an app release, not per item. Unlike a
 * merchant return policy, these benefits are a property of the card, not
 * the purchase, so there's no need for the per-item search-grounded
 * Gemini lookup used for return policies/warranties.
 *
 * Two layers make up the dataset:
 *  - [networks]: the network-level baseline (Visa, Mastercard, Amex,
 *    Discover) -- what a card gets if no bank-specific program applies.
 *  - [issuers]: bank-specific programs (Chase, Citi, ...) that ride on
 *    top of a network but publish their own, often more generous, terms
 *    -- e.g. Chase Sapphire's extended warranty is a Chase benefit, not
 *    a Visa/Mastercard one, and differs from the plain Visa Signature
 *    baseline. Most issuers (Capital One, for example) don't run their
 *    own program and just pass through their network's terms, so they
 *    have no entry here and the network baseline applies.
 */
@JsonClass(generateAdapter = true)
data class CardBenefitsDataset(
    val asOf: String,
    val notes: String? = null,
    val networks: List<CardNetworkBenefits>,
    val issuers: List<CardIssuerBenefits> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CardNetworkBenefits(
    val network: String, // "VISA", "MASTERCARD", "AMEX", "DISCOVER"
    val displayName: String,
    val tiers: List<CardTierBenefits>
)

/**
 * A bank/issuer's own benefit program (e.g. Chase, Citi), which can
 * differ from -- and take priority over -- the generic terms of the
 * network(s) its cards ride on.
 */
@JsonClass(generateAdapter = true)
data class CardIssuerBenefits(
    val issuer: String, // "CHASE", "CITI", ...
    val displayName: String,
    val aliases: List<String> = emptyList(), // substrings to match against OCR'd payment method text
    val networks: List<String> = emptyList(), // which networks this issuer's cards typically ride ("VISA", "MASTERCARD")
    val tiers: List<CardTierBenefits>
)

@JsonClass(generateAdapter = true)
data class CardTierBenefits(
    val tier: String, // e.g. "TRADITIONAL", "SIGNATURE", "INFINITE", "ALL", "STANDARD", "SAPPHIRE"
    val displayName: String,
    val extendedWarranty: ExtendedWarrantyTerms,
    val purchaseProtection: PurchaseProtectionTerms? = null,
    val priceProtection: PriceProtectionTerms? = null,
    val claimPhone: String? = null,
    val exclusions: List<String> = emptyList(),
    val notes: String? = null,
    val confidence: String = "medium", // "high" | "medium" | "low"
    val sourceUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class ExtendedWarrantyTerms(
    val offered: Boolean,
    val doublesWarrantiesUnderMonths: Int? = null,
    val extensionMonthsForLongerWarranties: Int? = null,
    val maxOriginalWarrantyMonths: Int? = null,
    val perClaimCapUsd: Int? = null,
    val perYearCapUsd: Int? = null,
    val claimWindowDaysAfterFailure: Int? = null
)

@JsonClass(generateAdapter = true)
data class PurchaseProtectionTerms(
    val offered: Boolean,
    val windowDaysFromPurchase: Int? = null,
    val perClaimCapUsd: Int? = null,
    val perYearCapUsd: Int? = null,
    val coversTheft: Boolean = false,
    val coversAccidentalDamage: Boolean = false
)

@JsonClass(generateAdapter = true)
data class PriceProtectionTerms(
    val offered: Boolean,
    val windowDaysFromPurchase: Int? = null,
    val perClaimCapUsd: Int? = null,
    val maxClaimsPerYear: Int? = null
)

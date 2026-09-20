package com.davidkirsch.snapreturn.data.repository

import android.content.Context
import android.util.Log
import com.davidkirsch.snapreturn.data.model.CardBenefitsDataset
import com.davidkirsch.snapreturn.data.model.CardIssuerBenefits
import com.davidkirsch.snapreturn.data.model.CardNetworkBenefits
import com.davidkirsch.snapreturn.data.model.CardTierBenefits
import com.davidkirsch.snapreturn.domain.model.CoverageLayer
import com.davidkirsch.snapreturn.domain.model.CoverageType
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Curated, offline credit card benefit terms (extended warranty,
 * purchase protection, price protection) for the "pay with card X, get +N
 * months of coverage" flow on the warranty screen.
 *
 * Unlike [StorePolicyRepository]'s merchant return policies, these terms
 * are a property of the card (network and/or issuing bank), not the
 * individual purchase, so this is a small bundled asset refreshed with app
 * releases rather than a per-item search-grounded lookup. See
 * app/src/main/assets/card_network_benefits.json for sourcing notes and the
 * "as of" date -- these terms genuinely change (e.g. Discover dropped all
 * of them in 2018, Citi discontinued then re-added some on select cards,
 * Visa/Amex have trimmed benefits multiple times since), so that file
 * should be revisited periodically rather than treated as permanent.
 *
 * Terms come in two layers -- see [CardBenefitsDataset]'s kdoc. A single
 * "program" a user can select is represented by [CardProgramOption], which
 * can point at either layer; [getSelectablePrograms] returns the full
 * combined list for a detected network, and [getBenefitsForKey] resolves a
 * selection back to its terms.
 */
@Singleton
class CardBenefitRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val TAG = "CardBenefitRepository"
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val dataset: CardBenefitsDataset? by lazy { loadDataset() }

    private fun loadDataset(): CardBenefitsDataset? {
        return try {
            val json = context.assets.open("card_network_benefits.json")
                .bufferedReader()
                .use { it.readText() }
            moshi.adapter(CardBenefitsDataset::class.java).fromJson(json)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load card_network_benefits.json", e)
            null
        }
    }

    val asOf: String? get() = dataset?.asOf

    fun getNetworks(): List<CardNetworkBenefits> = dataset?.networks ?: emptyList()

    fun getNetwork(network: String): CardNetworkBenefits? =
        getNetworks().find { it.network.equals(network, ignoreCase = true) }

    fun getTiers(network: String): List<CardTierBenefits> =
        getNetwork(network)?.tiers ?: emptyList()

    fun getTierBenefits(network: String, tier: String): CardTierBenefits? =
        getTiers(network).find { it.tier.equals(tier, ignoreCase = true) }

    fun getIssuers(): List<CardIssuerBenefits> = dataset?.issuers ?: emptyList()

    fun getIssuer(issuer: String): CardIssuerBenefits? =
        getIssuers().find { it.issuer.equals(issuer, ignoreCase = true) }

    fun getIssuerTiers(issuer: String): List<CardTierBenefits> =
        getIssuer(issuer)?.tiers ?: emptyList()

    fun getIssuerTierBenefits(issuer: String, tier: String): CardTierBenefits? =
        getIssuerTiers(issuer).find { it.tier.equals(tier, ignoreCase = true) }

    /**
     * Best-effort network detection from a receipt's OCR'd payment method
     * text (e.g. "VISA ****1234", "MASTERCARD"). Receipts don't print card
     * tier (Signature/Infinite/World Elite/etc.), so tier still needs to
     * come from the user.
     */
    fun detectNetwork(paymentMethod: String?): String? {
        val method = paymentMethod?.uppercase() ?: return null
        return when {
            method.contains("VISA") -> "VISA"
            method.contains("MASTERCARD") || method.contains("MASTER CARD") -> "MASTERCARD"
            method.contains("AMEX") || method.contains("AMERICAN EXPRESS") -> "AMEX"
            method.contains("DISCOVER") -> "DISCOVER"
            else -> null
        }
    }

    /**
     * Best-effort issuing bank detection from OCR'd payment method text
     * (e.g. "CHASE SAPPHIRE ****1234"). Most receipts print only the
     * network, not the issuing bank, so this returns null far more often
     * than [detectNetwork] -- it's a bonus shortcut, not the primary path.
     * The primary path is [getSelectablePrograms], which lists issuer
     * programs as options alongside the network baseline so the user can
     * pick the right one even when nothing was auto-detected.
     */
    fun detectIssuer(paymentMethod: String?): String? {
        val method = paymentMethod?.uppercase() ?: return null
        return getIssuers().find { issuer -> issuer.aliases.any { method.contains(it) } }?.issuer
    }

    /**
     * One selectable "which card do I have" option on the warranty screen:
     * either an issuer-specific program (e.g. Chase Sapphire) or a
     * network's generic tier (e.g. Visa Signature). [key] round-trips
     * through [getBenefitsForKey].
     */
    data class CardProgramOption(
        val key: String,
        val displayName: String,
        val benefits: CardTierBenefits
    )

    private fun CardTierBenefits.isEligible() =
        extendedWarranty.offered || purchaseProtection?.offered == true || priceProtection?.offered == true

    /**
     * All the card programs a user could plausibly pick for a detected
     * network: issuer-specific programs first (more accurate when they
     * apply -- e.g. Chase's own extended warranty differs from generic
     * Visa Signature terms), then the network's own generic tiers as the
     * fallback baseline for everyone else. Both are filtered down to
     * programs that actually offer at least one benefit.
     */
    fun getSelectablePrograms(network: String): List<CardProgramOption> {
        val issuerOptions = getIssuers()
            .filter { issuer -> issuer.networks.any { it.equals(network, ignoreCase = true) } }
            .flatMap { issuer ->
                issuer.tiers.filter { it.isEligible() }.map { t ->
                    CardProgramOption("ISSUER|${issuer.issuer}|${t.tier}", t.displayName, t)
                }
            }

        val networkOptions = getTiers(network)
            .filter { it.isEligible() }
            .map { t -> CardProgramOption("NET|$network|${t.tier}", t.displayName, t) }

        return issuerOptions + networkOptions
    }

    /**
     * Resolves a [CardProgramOption.key] (or a legacy "NETWORK:TIER" key
     * from before issuer programs existed) back to its terms.
     */
    fun getBenefitsForKey(key: String): CardTierBenefits? {
        val parts = key.split("|")
        if (parts.size == 3) {
            return when (parts[0]) {
                "NET" -> getTierBenefits(parts[1], parts[2])
                "ISSUER" -> getIssuerTierBenefits(parts[1], parts[2])
                else -> null
            }
        }
        // Legacy key shape ("VISA:SIGNATURE") saved by older app versions.
        val legacyParts = key.split(":", limit = 2)
        val network = legacyParts.getOrNull(0)
        val tier = legacyParts.getOrNull(1)
        return if (network != null && tier != null) getTierBenefits(network, tier) else null
    }

    /**
     * Builds real CoverageLayers (extended warranty and/or purchase
     * protection) from this tier's curated terms, instead of the old
     * hardcoded "always +1 year" assumption.
     *
     * Extended warranty eligibility/length follows each program's actual
     * rule: if the original manufacturer warranty is at or under
     * [CardTierBenefits.extendedWarranty]'s doublesWarrantiesUnderMonths
     * threshold, the benefit doubles it; otherwise a flat
     * extensionMonthsForLongerWarranties is added, capped by
     * maxOriginalWarrantyMonths (Mastercard, for example, doesn't cover
     * original warranties over 12 months at all). Purchase protection (or
     * Mastercard's price protection) is a separate, purchase-date-relative
     * window, independent of the manufacturer warranty length.
     *
     * Returns an empty list if this tier offers neither benefit, or if the
     * item's original warranty is outside the eligible range.
     */
    fun buildCoverageLayers(
        tier: CardTierBenefits,
        purchaseDate: LocalDate,
        originalWarrantyMonths: Int?
    ): List<CoverageLayer> {
        val layers = mutableListOf<CoverageLayer>()
        val sourceNote = tier.notes ?: tier.sourceUrl?.let { "Source: $it" }
        val requirements = listOf("Itemized store receipt", "Credit card statement showing the purchase", "Original manufacturer warranty terms")

        val ew = tier.extendedWarranty
        val original = originalWarrantyMonths?.takeIf { it > 0 }
        if (ew.offered && original != null) {
            val maxOriginal = ew.maxOriginalWarrantyMonths
            val eligible = maxOriginal == null || original <= maxOriginal
            if (eligible) {
                val extensionMonths = if (ew.doublesWarrantiesUnderMonths != null && original <= ew.doublesWarrantiesUnderMonths) {
                    original
                } else {
                    ew.extensionMonthsForLongerWarranties
                }
                if (extensionMonths != null && extensionMonths > 0) {
                    val cardStart = purchaseDate.plusMonths(original.toLong())
                    val capNote = listOfNotNull(
                        ew.perClaimCapUsd?.let { "up to $${"%,d".format(it)} per claim" },
                        ew.perYearCapUsd?.let { "$${"%,d".format(it)} per year" }
                    ).joinToString(", ").ifBlank { null }
                    layers.add(
                        CoverageLayer(
                            type = CoverageType.CREDIT_CARD_EXTENDED,
                            providerName = tier.displayName,
                            durationMonths = extensionMonths,
                            startDateString = cardStart.toString(),
                            expiryDateString = cardStart.plusMonths(extensionMonths.toLong()).toString(),
                            claimPortalUrl = tier.sourceUrl,
                            supportPhone = tier.claimPhone,
                            coversAccidental = false,
                            requirements = requirements,
                            claimSteps = listOf(
                                "Get a repair estimate or denial letter from the manufacturer",
                                "Export proof of purchase from SnapReturn",
                                "File within ${ew.claimWindowDaysAfterFailure ?: 60} days of the failure via ${tier.claimPhone ?: "your card issuer's claims line"}"
                            ),
                            coveredSummary = "Extends the manufacturer warranty by $extensionMonths month(s)" +
                                (capNote?.let { ", $it" } ?: ""),
                            exclusionsSummary = tier.exclusions.joinToString(", ").ifBlank { sourceNote }
                        )
                    )
                }
            }
        }

        val pp = tier.purchaseProtection
        if (pp != null && pp.offered && pp.windowDaysFromPurchase != null) {
            val ppExpiry = purchaseDate.plusDays(pp.windowDaysFromPurchase.toLong())
            val capNote = listOfNotNull(
                pp.perClaimCapUsd?.let { "up to $${"%,d".format(it)} per claim" },
                pp.perYearCapUsd?.let { "$${"%,d".format(it)} per year" }
            ).joinToString(", ").ifBlank { null }
            val covers = listOfNotNull(
                "theft".takeIf { pp.coversTheft },
                "accidental damage".takeIf { pp.coversAccidentalDamage }
            ).joinToString(" and ")
            layers.add(
                CoverageLayer(
                    type = CoverageType.CREDIT_CARD_PURCHASE_PROTECTION,
                    providerName = tier.displayName,
                    durationMonths = 0,
                    startDateString = purchaseDate.toString(),
                    expiryDateString = ppExpiry.toString(),
                    claimPortalUrl = tier.sourceUrl,
                    supportPhone = tier.claimPhone,
                    coversAccidental = pp.coversAccidentalDamage,
                    requirements = requirements,
                    claimSteps = listOf(
                        "File a police report if the item was stolen",
                        "Export proof of purchase from SnapReturn",
                        "File within ${pp.windowDaysFromPurchase} days of purchase via ${tier.claimPhone ?: "your card issuer's claims line"}"
                    ),
                    coveredSummary = "Covers $covers for ${pp.windowDaysFromPurchase} days from purchase" +
                        (capNote?.let { ", $it" } ?: ""),
                    exclusionsSummary = tier.exclusions.joinToString(", ").ifBlank { sourceNote }
                )
            )
        }

        return layers
    }
}

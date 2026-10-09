package com.davidkirsch.snapreturn.domain.model

/**
 * SnapReturn's plans. There used to be a third, PREMIUM, between these two; it was folded
 * into PRO, and anyone still holding a Premium subscription gets Pro (see [fromName] and
 * BillingRepositoryImpl.getTierForProducts).
 */
enum class SubscriptionTier {
    FREE,
    PRO;

    companion object {
        /**
         * Parses a stored tier name (SharedPreferences, Firestore). The retired "PREMIUM"
         * maps to [PRO]; anything unknown or missing maps to [FREE]. Use this instead of
         * valueOf, which would throw on values written by older app versions.
         */
        fun fromName(name: String?): SubscriptionTier = when (name?.uppercase()) {
            "PRO", "PREMIUM" -> PRO
            else -> FREE
        }
    }
}

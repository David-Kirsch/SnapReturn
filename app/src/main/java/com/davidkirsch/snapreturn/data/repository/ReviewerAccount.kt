package com.davidkirsch.snapreturn.data.repository

import com.google.firebase.auth.FirebaseAuth

/**
 * Google Play's app reviewers sign in and out of one shared account on every review pass, and
 * Play's review policy forbids them from making a purchase or starting a trial themselves (see
 * Play Console > App content > Sign in details). This account's Pro entitlement is granted once,
 * by hand, directly in Firestore -- it is not backed by a real Play purchase, so Play Billing
 * will always report "no active subscription" for it.
 *
 * Every place that would otherwise let a Play-Billing-driven determination write this account's
 * subscription state to Firestore (or clear it) must check [isCurrentUser] first and skip that
 * write. Without this, the ordinary "no purchase found -> sync FREE to Firestore" logic that
 * runs for every real user would immediately clobber the manual override the moment this
 * account signs in, since Play correctly (but unhelpfully, for this one account) has no
 * purchase on file for it.
 */
object ReviewerAccount {
    private const val EMAIL = "playreviewer@snapreturn.app"

    fun isCurrentUser(): Boolean =
        FirebaseAuth.getInstance().currentUser?.email?.equals(EMAIL, ignoreCase = true) == true
}

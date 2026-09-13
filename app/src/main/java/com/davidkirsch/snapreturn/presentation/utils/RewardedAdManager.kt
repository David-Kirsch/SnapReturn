package com.davidkirsch.snapreturn.presentation.utils

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RewardedAdManager handles Google Mobile Ads (AdMob) Rewarded Video Ads for SnapReturn.
 * Allows Free Tier users to watch a short video ad to unlock temporary (2-day) price drop tracking.
 */
@Singleton
class RewardedAdManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "RewardedAdManager"
        private const val PROD_REWARDED_AD_UNIT_ID = "ca-app-pub-6772265011473177/2446174205"
        private const val TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

        private val REWARDED_AD_UNIT_ID = if (com.davidkirsch.snapreturn.BuildConfig.DEBUG) {
            TEST_REWARDED_AD_UNIT_ID
        } else {
//            PROD_REWARDED_AD_UNIT_ID
            //remove test ad once production is ready
            TEST_REWARDED_AD_UNIT_ID
        }
    }

    private var rewardedAd: RewardedAd? = null
    private var isLoading = false
    private var isInitialized = false

    init {
        initializeMobileAds()
    }

    private fun initializeMobileAds() {
        try {
            MobileAds.initialize(context) {
                isInitialized = true
                Log.d(TAG, "Mobile Ads SDK initialized successfully.")
                loadRewardedAd()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Mobile Ads SDK", e)
        }
    }

    /**
     * Loads a Rewarded Video Ad in the background.
     */
    fun loadRewardedAd() {
        if (isLoading || (rewardedAd != null)) return
        isLoading = true

        val adRequest = AdRequest.Builder().build()
        RewardedAd.load(
            context,
            REWARDED_AD_UNIT_ID,
            adRequest,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    Log.d(TAG, "Rewarded ad loaded successfully.")
                    rewardedAd = ad
                    isLoading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Rewarded ad failed to load: ${error.message} (code ${error.code})")
                    rewardedAd = null
                    isLoading = false
                }
            }
        )
    }

    /**
     * Shows the loaded Rewarded Video Ad if ready.
     * @param activity Current activity context to display the full screen ad
     * @param onRewardEarned Callback triggered when user finishes watching the ad and earns the reward
     * @param onAdDismissed Callback triggered when the ad is closed or dismissed
     */
    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onAdDismissed: () -> Unit = {}
    ) {
        val currentAd = rewardedAd
        if (currentAd != null) {
            var rewardEarned = false

            currentAd.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    Log.d(TAG, "Rewarded ad dismissed.")
                    rewardedAd = null
                    loadRewardedAd()
                    if (!rewardEarned) {
                        onAdDismissed()
                    }
                }

                override fun onAdFailedToShowFullScreenContent(error: com.google.android.gms.ads.AdError) {
                    Log.e(TAG, "Rewarded ad failed to show: ${error.message}")
                    rewardedAd = null
                    loadRewardedAd()
                    // Fallback to giving reward so user experience isn't broken
                    onRewardEarned()
                }
            }

            currentAd.show(activity) { rewardItem ->
                Log.d(TAG, "User earned reward: ${rewardItem.type} (${rewardItem.amount})")
                rewardEarned = true
                onRewardEarned()
            }
        } else {
            Log.w(TAG, "No rewarded ad available. Triggering direct reward fallback.")
            loadRewardedAd()
            onRewardEarned()
        }
    }

    /**
     * Checks if a rewarded ad is loaded and ready to be shown.
     */
    fun isAdLoaded(): Boolean = rewardedAd != null
}

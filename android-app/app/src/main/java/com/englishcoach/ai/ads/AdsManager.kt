package com.englishcoach.ai.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.englishcoach.ai.BuildConfig
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AdMob for free users only (blueprint 13.2):
 *  - Banner on Home
 *  - Interstitial after a completed lesson (paced, natural transition only)
 *  - Rewarded for optional extra practice (user initiated, reward stated first)
 * Never during AI speaking, listening or tests. Hidden for Premium and when offline.
 * Consent is gathered with Google's UMP SDK before any ad request.
 */
class AdsManager(private val context: Context, private val scope: CoroutineScope) {

    private val tag = "Ads"
    private val consentInfo: ConsentInformation = UserMessagingPlatform.getConsentInformation(context)
    private val initStarted = AtomicBoolean(false)

    private val _sdkReady = MutableStateFlow(false)
    val sdkReady: StateFlow<Boolean> = _sdkReady.asStateFlow()

    private val _rewardedReady = MutableStateFlow(false)
    val rewardedReady: StateFlow<Boolean> = _rewardedReady.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var loadingInterstitial = false
    private var loadingRewarded = false

    /** Call from the Activity on start. Safe to call repeatedly. */
    fun gatherConsent(activity: Activity, isPremium: Boolean) {
        val params = ConsentRequestParameters.Builder().setTagForUnderAgeOfConsent(false).build()
        consentInfo.requestConsentInfoUpdate(activity, params, {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                if (error != null) Log.w(tag, "Consent form: ${error.message}")
                _privacyOptionsRequired.value =
                    consentInfo.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                if (consentInfo.canRequestAds() && !isPremium) initSdk()
            }
        }, { error ->
            Log.w(tag, "Consent info update failed: ${error.message}")
            if (consentInfo.canRequestAds() && !isPremium) initSdk()
        })
        // Consent from a previous session lets us start immediately.
        if (consentInfo.canRequestAds() && !isPremium) initSdk()
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error != null) Log.w(tag, "Privacy options: ${error.message}")
        }
    }

    private fun initSdk() {
        if (!initStarted.compareAndSet(false, true)) return
        MobileAds.setRequestConfiguration(
            RequestConfiguration.Builder()
                .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_PG)
                .build()
        )
        scope.launch(Dispatchers.IO) {
            MobileAds.initialize(context) {
                scope.launch(Dispatchers.Main) {
                    _sdkReady.value = true
                    preloadInterstitial()
                    preloadRewarded()
                }
            }
        }
    }

    fun preloadInterstitial() {
        if (!_sdkReady.value || interstitial != null || loadingInterstitial) return
        loadingInterstitial = true
        InterstitialAd.load(context, BuildConfig.ADMOB_INTERSTITIAL_ID, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad; loadingInterstitial = false }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.d(tag, "Interstitial failed: ${error.message}"); interstitial = null; loadingInterstitial = false
                }
            })
    }

    fun preloadRewarded() {
        if (!_sdkReady.value || rewarded != null || loadingRewarded) return
        loadingRewarded = true
        RewardedAd.load(context, BuildConfig.ADMOB_REWARDED_ID, AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) { rewarded = ad; loadingRewarded = false; _rewardedReady.value = true }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.d(tag, "Rewarded failed: ${error.message}"); rewarded = null; loadingRewarded = false; _rewardedReady.value = false
                }
            })
    }

    /** Shows an interstitial if one is ready; [onDone] always runs (learning is never blocked). */
    fun showInterstitial(activity: Activity, onDone: () -> Unit) {
        val ad = interstitial
        if (ad == null) { preloadInterstitial(); onDone(); return }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { interstitial = null; preloadInterstitial(); onDone() }
            override fun onAdFailedToShowFullScreenContent(e: AdError) { interstitial = null; preloadInterstitial(); onDone() }
        }
        ad.show(activity)
    }

    fun hasInterstitial() = interstitial != null

    /** Rewarded ad; [onReward] only runs when AdMob reports the reward was earned. */
    fun showRewarded(activity: Activity, onReward: () -> Unit, onClosed: (earned: Boolean) -> Unit) {
        val ad = rewarded
        if (ad == null) { preloadRewarded(); onClosed(false); return }
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewarded = null; _rewardedReady.value = false; preloadRewarded(); onClosed(earned)
            }
            override fun onAdFailedToShowFullScreenContent(e: AdError) {
                rewarded = null; _rewardedReady.value = false; preloadRewarded(); onClosed(false)
            }
        }
        ad.show(activity) { earned = true; onReward() }
    }
}

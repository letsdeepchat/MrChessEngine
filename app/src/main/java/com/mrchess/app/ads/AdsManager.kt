package com.mrchess.app.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.mrchess.app.BuildConfig
import com.mrchess.core.premium.InterstitialPolicy
import com.mrchess.core.premium.Tier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * AdMob for the free plan. Every ad of the app goes through here:
 *  - banners only at the end of scrolling lists ([AdBanner]), never on a screen with a board in view;
 *  - a full-screen ad only when the player closes a finished game's summary ([afterSummary]), at the pace
 *    of [InterstitialPolicy]. Never at launch, in a game, or in Puzzles and Learn.
 *
 * Paid plans load nothing, not even the SDK. Nothing is requested before Google's consent form (UMP) allows
 * it. Without ad unit ids (a release built without them) ads stay off.
 */
class AdsManager(private val context: Context, private val tier: StateFlow<Tier>, private val scope: CoroutineScope) {
    private val sdkReady = MutableStateFlow(false)
    /** Ads may be requested and shown now. */
    val on: StateFlow<Boolean> = combine(sdkReady, tier) { r, t -> r && !t.adFree }.stateIn(scope, SharingStarted.Eagerly, false)
    private val consent: ConsentInformation by lazy { UserMessagingPlatform.getConsentInformation(context) }
    private val _privacyChoices = MutableStateFlow(false)
    /** Where the law asks for it, Settings offers the consent form again. */
    val privacyChoices: StateFlow<Boolean> = _privacyChoices

    private var policy = InterstitialPolicy(now())
    private var interstitial: InterstitialAd? = null
    private var loading = false
    private var started = false

    private fun now() = SystemClock.elapsedRealtime()

    /** Once the player is past the welcome screen: consent first, then the SDK. */
    fun start(activity: Activity) {
        if (started || !configured || tier.value.adFree) return
        started = true
        quietly {
            consent.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { e ->
                    if (e != null) Log.w(TAG, "consent form: ${e.message}")
                    consentKnown()
                }
            }, { e -> Log.w(TAG, "consent info: ${e.message}"); started = false; consentKnown() })
            consentKnown() // the answer given earlier is enough to begin
        }
    }

    private fun consentKnown() {
        _privacyChoices.value = consent.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        if (!consent.canRequestAds() || sdkReady.value) return
        scope.launch(Dispatchers.IO) { quietly { MobileAds.initialize(context) { sdkReady.value = true } } }
    }

    fun showPrivacyChoices(activity: Activity) = quietly { UserMessagingPlatform.showPrivacyOptionsForm(activity) { e -> if (e != null) Log.w(TAG, "privacy options: ${e.message}") } }

    /** A game ended: counts towards the next full-screen ad, and gets one ready in time. */
    fun gameFinished() {
        policy = policy.gameFinished()
        if (!on.value || interstitial != null || loading || policy.gamesSince < InterstitialPolicy.MIN_GAMES) return
        loading = true
        scope.launch(Dispatchers.Main) {
            quietly {
                InterstitialAd.load(context, BuildConfig.ADMOB_INTERSTITIAL_ID, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad; loading = false }
                    override fun onAdFailedToLoad(e: LoadAdError) { loading = false; Log.i(TAG, "no full-screen ad: ${e.code}") }
                })
            }
        }
    }

    /** The player closed a finished game's summary, or left a finished online game. Shows an ad if one is due and ready; never waits. */
    fun afterSummary(activity: Activity) {
        val ad = interstitial ?: return
        if (!on.value || !policy.mayShow(now())) return
        interstitial = null
        policy = policy.shown(now())
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdFailedToShowFullScreenContent(e: AdError) { Log.w(TAG, "full-screen ad: ${e.message}") }
        }
        quietly { ad.show(activity) }
    }

    /** An ad must never be the reason the app fails. */
    private inline fun quietly(block: () -> Unit) { runCatching(block).onFailure { Log.w(TAG, "ads unavailable", it) } }

    companion object {
        private const val TAG = "MrChessAds"
        val configured: Boolean get() = BuildConfig.ADMOB_BANNER_ID.isNotEmpty() && BuildConfig.ADMOB_INTERSTITIAL_ID.isNotEmpty()
    }
}

/** A banner for the end of a list. It takes no space until an ad has arrived, and none for paid plans, offline or without an ad. */
@Composable
fun AdBanner(ads: AdsManager, modifier: Modifier = Modifier) {
    val on by ads.on.collectAsStateWithLifecycle()
    if (!on) return
    val context = LocalContext.current
    val width = (LocalConfiguration.current.screenWidthDp - 32).coerceAtLeast(300)
    val size = remember(width) { AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, width) }
    var loaded by remember { mutableStateOf(false) }
    AndroidView(
        factory = { c ->
            AdView(c).apply {
                setAdSize(size)
                adUnitId = BuildConfig.ADMOB_BANNER_ID
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                adListener = object : AdListener() {
                    override fun onAdLoaded() { loaded = true }
                    override fun onAdFailedToLoad(e: LoadAdError) { loaded = false }
                }
                loadAd(AdRequest.Builder().build())
            }
        },
        onRelease = { it.destroy() },
        modifier = modifier.fillMaxWidth().height(if (loaded) size.height.dp else 0.dp),
    )
}

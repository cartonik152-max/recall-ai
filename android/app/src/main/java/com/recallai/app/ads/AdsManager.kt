package com.recallai.app.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.recallai.app.BuildConfig
import com.recallai.app.data.AgeBand
import com.recallai.app.data.SettingsStore
import com.recallai.app.ui.LocalContainer
import com.recallai.core.ads.AdPlacement
import com.recallai.core.ads.AdPolicy
import com.recallai.core.ads.StudyContext
import com.recallai.core.billing.Plan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

/**
 * Google AdMob, configured for a student audience:
 *  - EU consent via Google's User Messaging Platform before any ad request,
 *  - G-rated ads only, non-personalised for everyone under 16 (and unknown ages),
 *    child-directed treatment for under-13s, no advertising ID (removed from the manifest),
 *  - one full-screen ad after a finished quiz/flashcard session, at most 4 a day ([AdPolicy]),
 *  - never for Pro/Ultra, never during studying, the AI Teacher or Panic Mode.
 * Debug builds use Google's official test ad unit.
 */
class AdsManager(private val app: Context, private val settings: SettingsStore, private val scope: CoroutineScope) {

    private val consent: ConsentInformation = UserMessagingPlatform.getConsentInformation(app)
    private val sdkStarted = AtomicBoolean(false)
    private var ad: InterstitialAd? = null
    private var loading = false
    private val shownFor = mutableSetOf<String>()

    private val isMinorOrUnknown: Boolean
        get() = settings.settings.value.ageBand != AgeBand.ADULT

    /** Call from the activity: gathers EU consent if required, then starts the SDK. */
    fun initialize(activity: Activity) {
        val params = ConsentRequestParameters.Builder().setTagForUnderAgeOfConsent(isMinorOrUnknown).build()
        consent.requestConsentInfoUpdate(
            activity, params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                    if (error != null) Log.w("Recall", "Consent form: ${error.message}")
                    if (consent.canRequestAds()) startSdk()
                }
            },
            { error ->
                Log.w("Recall", "Consent info: ${error.message}")
                if (consent.canRequestAds()) startSdk()
            },
        )
        if (consent.canRequestAds()) startSdk() // consent from a previous session
    }

    private fun startSdk() {
        if (!sdkStarted.compareAndSet(false, true)) return
        val band = settings.settings.value.ageBand
        MobileAds.setRequestConfiguration(
            RequestConfiguration.Builder()
                .setTagForChildDirectedTreatment(
                    if (band == AgeBand.UNDER_13) RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_TRUE
                    else RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_UNSPECIFIED,
                )
                .setTagForUnderAgeOfConsent(
                    if (isMinorOrUnknown) RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_TRUE
                    else RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_FALSE,
                )
                .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_G)
                .build(),
        )
        scope.launch(Dispatchers.IO) {
            MobileAds.initialize(app) {}
            launch(Dispatchers.Main) { preload() }
        }
    }

    fun preload() {
        if (!sdkStarted.get() || ad != null || loading) return
        loading = true
        InterstitialAd.load(app, BuildConfig.ADMOB_INTERSTITIAL_ID, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(loaded: InterstitialAd) { ad = loaded; loading = false }
            override fun onAdFailedToLoad(error: LoadAdError) { ad = null; loading = false; Log.i("Recall", "Ad not loaded: ${error.message}") }
        })
    }

    private fun today() = LocalDate.now().toString()

    /**
     * Shows a full-screen ad after a finished session, if the rules allow and one is ready.
     * [sessionId] makes sure re-opening the same results screen never shows a second ad.
     */
    fun showAfterSession(activity: Activity, plan: Plan, placement: AdPlacement, context: StudyContext, sessionId: String) {
        if (sessionId in shownFor) return
        val allowed = AdPolicy.canShow(plan, placement, context, settings.adsShownOn(today()), sdkStarted.get() && consent.canRequestAds(), Random.nextDouble())
        if (!allowed) return
        val ready = ad ?: run { preload(); return }
        shownFor += sessionId
        ready.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() { settings.recordAdShown(today()) }
            override fun onAdDismissedFullScreenContent() { ad = null; preload() }
            override fun onAdFailedToShowFullScreenContent(error: AdError) { ad = null; preload() }
        }
        ad = null
        ready.show(activity)
    }
}

/** Shows the post-session ad when a results screen appears (no-op for Pro/Ultra or when capped). */
@Composable
fun AdAfterSession(placement: AdPlacement, context: StudyContext, sessionId: String) {
    val c = LocalContainer.current
    val activity = LocalContext.current.findActivity()
    LaunchedEffect(sessionId) {
        // Let the results screen render first so the ad clearly follows the finished session.
        kotlinx.coroutines.delay(700)
        if (activity != null) c.ads.showAfterSession(activity, c.plan.value, placement, context, sessionId)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

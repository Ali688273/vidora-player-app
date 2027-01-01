package com.vidora.player

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import com.adivery.sdk.Adivery
import com.adivery.sdk.AdiveryAdListener
import com.adivery.sdk.AdiveryBannerAdView
import com.adivery.sdk.AdiveryListener
import com.adivery.sdk.BannerSize
import ir.tapsell.plus.AdRequestCallback
import ir.tapsell.plus.TapsellPlus
import ir.tapsell.plus.model.AdNetworkError
import ir.tapsell.plus.model.AdNetworks
import ir.tapsell.plus.model.TapsellPlusAdModel
import java.util.Calendar

/**
 * Vidora ads — Ali's standing rule:
 * Adivery FIRST: banner + interstitial + app-open + rewarded.
 * Tapsell fallback only: existing interstitial + rewarded (no new Tapsell IDs).
 */
object AdsManager {
    private const val TAG = "VidoraAds"
    private const val PREFS = "vidora_ads"
    private const val OPEN_COUNT = "player_open_count"
    private const val SHOW_AFTER_OPENS = 4
    private const val APP_OPEN_AWAY_MS = 3 * 60 * 1000L
    private const val BANNER_HIDE_MS = 30 * 60 * 1000L

    private var initialized = false
    private var tapsellInitialized = false
    private var lifecycleRegistered = false
    private var showingAd = false
    private var tapsellInterstitialId: String? = null
    private var tapsellRewardedId: String? = null
    private var activeActivity: Activity? = null
    private var rewardCallback: (() -> Unit)? = null
    private var startedActivities = 0
    private var backgroundAt = 0L
    private val handler = Handler(Looper.getMainLooper())

    private val adiveryListener = object : AdiveryListener() {
        override fun onInterstitialAdClosed(placementId: String) {
            if (placementId != BuildConfig.ADIVERY_INTERSTITIAL) return
            finishAd(); prepareAll(activeActivity)
        }
        override fun onRewardedAdClosed(placementId: String, isRewarded: Boolean) {
            if (placementId != BuildConfig.ADIVERY_REWARDED) return
            val cb = rewardCallback
            finishAd()
            if (isRewarded) grantReward(cb)
            prepareAll(activeActivity)
        }
        override fun onAppOpenAdClosed(placementId: String) {
            if (placementId != BuildConfig.ADIVERY_APP_OPEN) return
            showingAd = false
            activeActivity?.let { runCatching { Adivery.prepareAppOpenAd(it, BuildConfig.ADIVERY_APP_OPEN) } }
        }
    }

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext as Application
        runCatching {
            Adivery.setLoggingEnabled(false)
            Adivery.configure(app, BuildConfig.ADIVERY_APP_ID)
            Adivery.addGlobalListener(adiveryListener)
            Adivery.prepareInterstitialAd(app, BuildConfig.ADIVERY_INTERSTITIAL)
            Adivery.prepareRewardedAd(app, BuildConfig.ADIVERY_REWARDED)
            // prepareAppOpenAd needs an Activity, not the Application.
            if (BuildConfig.ADIVERY_APP_OPEN.isNotBlank() && context is Activity)
                Adivery.prepareAppOpenAd(context, BuildConfig.ADIVERY_APP_OPEN)
        }.onFailure { Log.e(TAG, "Adivery init", it) }
        runCatching {
            TapsellPlus.initialize(app, BuildConfig.TAPSELL_KEY,
                object : ir.tapsell.plus.TapsellPlusInitListener {
                    override fun onInitializeSuccess(adNetworks: AdNetworks) { tapsellInitialized = true }
                    override fun onInitializeFailed(adNetworks: AdNetworks, error: AdNetworkError) {
                        Log.e(TAG, "Tapsell init failed: ${error.errorMessage}")
                    }
                })
        }.onFailure { Log.e(TAG, "Tapsell init", it) }
        registerLifecycle(app)
    }

    private fun registerLifecycle(app: Application) {
        if (lifecycleRegistered) return
        lifecycleRegistered = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                val wasBackground = startedActivities == 0 && backgroundAt > 0L
                startedActivities++
                if (activity is PlayerActivity) { prepareInterstitial(activity); registerPlayerOpen(activity) }
                if (wasBackground && activity is MainActivity) maybeShowAppOpen(activity)
                // Preload app-open on first launch (initialize may only have the Application).
                if (!wasBackground && activity is MainActivity &&
                    BuildConfig.ADIVERY_APP_OPEN.isNotBlank())
                    runCatching { Adivery.prepareAppOpenAd(activity, BuildConfig.ADIVERY_APP_OPEN) }
            }
            override fun onActivityStopped(activity: Activity) {
                startedActivities = maxOf(0, startedActivities - 1)
                if (startedActivities == 0) backgroundAt = System.currentTimeMillis()
            }
            override fun onActivityCreated(a: Activity, b: android.os.Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: android.os.Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    private fun maybeShowAppOpen(activity: Activity) {
        if (BuildConfig.ADIVERY_APP_OPEN.isBlank() || showingAd) return
        if (System.currentTimeMillis() - backgroundAt < APP_OPEN_AWAY_MS) return
        if (!dailyCapOk(activity, "app_open", 2)) return
        if (runCatching { Adivery.isLoaded(BuildConfig.ADIVERY_APP_OPEN) }.getOrDefault(false)) {
            showingAd = true; activeActivity = activity
            bumpDaily(activity, "app_open")
            runCatching { Adivery.showAppOpenAd(activity, BuildConfig.ADIVERY_APP_OPEN) }
                .onFailure { showingAd = false }
        } else runCatching { Adivery.prepareAppOpenAd(activity, BuildConfig.ADIVERY_APP_OPEN) }
    }

    fun loadBanner(activity: Activity, container: ViewGroup) {
        initialize(activity)
        if (BuildConfig.ADIVERY_BANNER.isBlank() || bannerHidden(activity)) {
            container.visibility = View.GONE; return
        }
        if (container.childCount > 0) return
        container.visibility = View.VISIBLE
        val banner = AdiveryBannerAdView(activity).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setPlacementId(BuildConfig.ADIVERY_BANNER)
            setBannerSize(BannerSize.BANNER)
            setBannerAdListener(object : AdiveryAdListener() {
                override fun onAdLoaded() { container.visibility = View.VISIBLE }
                override fun onAdShown() {}
                override fun onAdClicked() {}
                override fun onError(reason: String) {
                    Log.w(TAG, "Adivery banner: $reason")
                    container.removeView(this@apply)
                    handler.postDelayed({ loadBanner(activity, container) }, 30_000L)
                }
            })
        }
        container.addView(banner)
        banner.loadAd()
    }

    private fun bannerHidden(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong("banner_hidden_until", 0L) > System.currentTimeMillis()

    private fun grantReward(cb: (() -> Unit)?) {
        activeActivity?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()
            ?.putLong("banner_hidden_until", System.currentTimeMillis() + BANNER_HIDE_MS)?.apply()
        cb?.invoke()
    }

    private fun registerPlayerOpen(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val count = prefs.getInt(OPEN_COUNT, 0) + 1
        if (count >= SHOW_AFTER_OPENS) {
            prefs.edit().putInt(OPEN_COUNT, 0).apply()
            handler.postDelayed({
                if (!activity.isFinishing && !activity.isDestroyed && !showingAd)
                    showInterstitial(activity)
            }, 900L)
        } else prefs.edit().putInt(OPEN_COUNT, count).apply()
    }

    private fun prepareAll(activity: Activity?) {
        if (activity == null) return
        runCatching { Adivery.prepareInterstitialAd(activity, BuildConfig.ADIVERY_INTERSTITIAL) }
        runCatching { Adivery.prepareRewardedAd(activity, BuildConfig.ADIVERY_REWARDED) }
        prepareInterstitial(activity); prepareRewarded(activity)
    }

    fun prepareInterstitial(activity: Activity) {
        runCatching { Adivery.prepareInterstitialAd(activity, BuildConfig.ADIVERY_INTERSTITIAL) }
        if (!tapsellInitialized || !tapsellInterstitialId.isNullOrBlank()) return
        runCatching {
            TapsellPlus.requestInterstitialAd(activity, BuildConfig.TAPSELL_INTERSTITIAL,
                object : AdRequestCallback() {
                    override fun response(adModel: TapsellPlusAdModel) { tapsellInterstitialId = adModel.responseId }
                    override fun error(message: String) { Log.w(TAG, "Tapsell interstitial: $message") }
                })
        }
    }

    fun prepareRewarded(activity: Activity) {
        runCatching { Adivery.prepareRewardedAd(activity, BuildConfig.ADIVERY_REWARDED) }
        if (!tapsellInitialized || !tapsellRewardedId.isNullOrBlank()) return
        runCatching {
            TapsellPlus.requestRewardedVideoAd(activity, BuildConfig.TAPSELL_REWARDED,
                object : AdRequestCallback() {
                    override fun response(adModel: TapsellPlusAdModel) { tapsellRewardedId = adModel.responseId }
                    override fun error(message: String) { Log.w(TAG, "Tapsell rewarded: $message") }
                })
        }
    }

    fun showInterstitial(activity: Activity) {
        if (showingAd || activity.isFinishing || activity.isDestroyed) return
        if (!dailyCapOk(activity, "interstitial", 4)) return
        // Adivery first
        if (runCatching { Adivery.isLoaded(BuildConfig.ADIVERY_INTERSTITIAL) }.getOrDefault(false)) {
            pausePlayer(activity); showingAd = true; activeActivity = activity; rewardCallback = null
            bumpDaily(activity, "interstitial")
            runCatching { Adivery.showAd(BuildConfig.ADIVERY_INTERSTITIAL) }
                .onFailure { finishAd(); showTapsellInterstitial(activity) }
            return
        }
        prepareInterstitial(activity)
        showTapsellInterstitial(activity)
    }

    private fun showTapsellInterstitial(activity: Activity) {
        val id = tapsellInterstitialId
        if (id.isNullOrBlank()) return
        pausePlayer(activity); showingAd = true; activeActivity = activity
        bumpDaily(activity, "interstitial")
        runCatching {
            TapsellAdShowListener.showInterstitial(activity, id,
                { },
                { tapsellInterstitialId = null; finishAd(); prepareInterstitial(activity) },
                { tapsellInterstitialId = null; finishAd(); prepareInterstitial(activity) })
        }.onFailure { tapsellInterstitialId = null; finishAd() }
    }

    fun showRewarded(activity: Activity, onRewarded: () -> Unit) {
        if (showingAd || activity.isFinishing || activity.isDestroyed) return
        // Adivery first; reward only after full watch
        if (runCatching { Adivery.isLoaded(BuildConfig.ADIVERY_REWARDED) }.getOrDefault(false)) {
            pausePlayer(activity); showingAd = true; activeActivity = activity; rewardCallback = onRewarded
            runCatching { Adivery.showAd(BuildConfig.ADIVERY_REWARDED) }
                .onFailure { showingAd = false; showTapsellRewarded(activity, onRewarded) }
            return
        }
        prepareRewarded(activity)
        showTapsellRewarded(activity, onRewarded)
    }

    private fun showTapsellRewarded(activity: Activity, onRewarded: () -> Unit) {
        val id = tapsellRewardedId
        if (id.isNullOrBlank()) return
        pausePlayer(activity); showingAd = true; activeActivity = activity
        var earned = false
        runCatching {
            TapsellAdShowListener.showRewarded(activity, id,
                { },
                {
                    tapsellRewardedId = null; finishAd()
                    if (earned) grantReward(onRewarded)
                    prepareRewarded(activity)
                },
                { earned = true },
                { tapsellRewardedId = null; finishAd(); prepareRewarded(activity) })
        }.onFailure { tapsellRewardedId = null; finishAd() }
    }

    private fun finishAd() {
        showingAd = false
        val a = activeActivity
        rewardCallback = null
        if (a != null) resumePlayer(a)
    }

    private fun pausePlayer(activity: Activity) {
        if (activity !is PlayerActivity) return
        val p = activity.player
        if (p != null && p.isPlaying) {
            activity.wasPlayingBeforeWindowFocusLoss = true
            p.pause(); activity.updatePauseButton(); activity.updateCenterPlayButton()
        }
    }

    private fun resumePlayer(activity: Activity) {
        if (activity !is PlayerActivity || activity.isExitingPlayer ||
            activity.isInPictureInPictureMode) return
        if (activity.wasPlayingBeforeWindowFocusLoss) {
            activity.player?.play()
            activity.wasPlayingBeforeWindowFocusLoss = false
            activity.updatePauseButton(); activity.updateCenterPlayButton()
        }
    }

    private fun dayKey(name: String): String {
        val c = Calendar.getInstance()
        return "${name}_${c.get(Calendar.YEAR)}_${c.get(Calendar.DAY_OF_YEAR)}"
    }
    private fun dailyCapOk(context: Context, name: String, cap: Int): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(dayKey(name), 0) < cap
    private fun bumpDaily(context: Context, name: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putInt(dayKey(name), prefs.getInt(dayKey(name), 0) + 1).apply()
    }

    internal fun isShowingAd(): Boolean = showingAd
    internal fun onPlayerWindowFocusGained(activity: PlayerActivity) { if (showingAd) return }
}

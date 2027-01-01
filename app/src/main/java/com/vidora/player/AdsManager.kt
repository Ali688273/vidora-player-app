package com.vidora.player

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import java.lang.ref.WeakReference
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
    private var tapsellInitStarted = false
    private var lifecycleRegistered = false
    private var showingAd = false
    private var tapsellInterstitialId: String? = null
    private var tapsellRewardedId: String? = null
    // Weak references: a singleton must not keep a destroyed
    // Activity (and its whole view tree) alive forever.
    private var activeActivityRef: WeakReference<Activity>? = null
    private var resumedActivityRef: WeakReference<Activity>? = null
    private var appContext: Context? = null
    private var pendingAppOpenAt = 0L
    private var rewardCallback: (() -> Unit)? = null
    private var startedActivities = 0
    private var backgroundAt = 0L

    private val activeActivity: Activity?
        get() = activeActivityRef?.get()

    private fun setActiveActivity(activity: Activity?) {
        activeActivityRef = activity?.let { WeakReference(it) }
    }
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
        if (initialized && (tapsellInitialized || tapsellInitStarted)) return
        val app = context.applicationContext as Application
        appContext = app
        // Register lifecycle first so app-open preload still happens
        // even if an ad SDK fails to configure below.
        registerLifecycle(app)
        // Skip Adivery entirely once configured: re-running this
        // would register the global listener a second time.
        val adiveryOk = if (initialized) true else runCatching {
            if (BuildConfig.ADIVERY_APP_ID.isBlank()) return@runCatching false
            Adivery.setLoggingEnabled(false)
            Adivery.configure(app, BuildConfig.ADIVERY_APP_ID)
            Adivery.addGlobalListener(adiveryListener)
            if (BuildConfig.ADIVERY_INTERSTITIAL.isNotBlank())
                Adivery.prepareInterstitialAd(app, BuildConfig.ADIVERY_INTERSTITIAL)
            if (BuildConfig.ADIVERY_REWARDED.isNotBlank())
                Adivery.prepareRewardedAd(app, BuildConfig.ADIVERY_REWARDED)
            // prepareAppOpenAd needs an Activity, not the Application.
            if (BuildConfig.ADIVERY_APP_OPEN.isNotBlank() && context is Activity)
                Adivery.prepareAppOpenAd(context, BuildConfig.ADIVERY_APP_OPEN)
            true
        }.onFailure { Log.e(TAG, "Adivery init", it) }.getOrDefault(false)
        // Only latch "initialized" on success, so a transient SDK
        // failure can be retried on the next initialize() call
        // instead of disabling ads for the whole process lifetime.
        initialized = adiveryOk
        if (tapsellInitialized || tapsellInitStarted) return
        tapsellInitStarted = true
        runCatching {
            if (BuildConfig.TAPSELL_KEY.isBlank()) return@runCatching
            TapsellPlus.initialize(app, BuildConfig.TAPSELL_KEY,
                object : ir.tapsell.plus.TapsellPlusInitListener {
                    override fun onInitializeSuccess(adNetworks: AdNetworks) {
                        tapsellInitialized = true
                        // Requests made before init finished were
                        // dropped; prepare the fallback ads now.
                        resumedActivityRef?.get()?.let { activity ->
                            prepareInterstitial(activity)
                            prepareRewarded(activity)
                        }
                    }
                    override fun onInitializeFailed(adNetworks: AdNetworks, error: AdNetworkError) {
                        tapsellInitStarted = false
                        Log.e(TAG, "Tapsell init failed: ${error.errorMessage}")
                    }
                })
        }.onFailure {
            tapsellInitStarted = false
            Log.e(TAG, "Tapsell init", it)
        }
    }

    private fun registerLifecycle(app: Application) {
        if (lifecycleRegistered) return
        lifecycleRegistered = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: android.os.Bundle?) {
                // Count a player open once per new player screen.
                // Counting in onActivityStarted also counted every
                // return from background/PiP as a new open.
                if (activity is PlayerActivity && savedInstanceState == null)
                    registerPlayerOpen(activity)
            }
            override fun onActivityStarted(activity: Activity) {
                val wasBackground = startedActivities == 0 && backgroundAt > 0L
                startedActivities++
                if (activity is PlayerActivity) prepareInterstitial(activity)
                // Show app-open from onActivityResumed: at "started"
                // the activity is not yet in the foreground.
                if (wasBackground && activity is MainActivity)
                    pendingAppOpenAt = System.currentTimeMillis()
                // Preload app-open on first launch (initialize may only have the Application).
                if (!wasBackground && activity is MainActivity &&
                    BuildConfig.ADIVERY_APP_OPEN.isNotBlank())
                    runCatching { Adivery.prepareAppOpenAd(activity, BuildConfig.ADIVERY_APP_OPEN) }
            }
            override fun onActivityResumed(activity: Activity) {
                resumedActivityRef = WeakReference(activity)
                // Only the resume that immediately follows the
                // background return counts; a stale pending flag
                // would show app-open when returning from the
                // player to Main much later.
                if (activity is MainActivity &&
                    pendingAppOpenAt > 0L &&
                    System.currentTimeMillis() - pendingAppOpenAt < 5_000L
                ) {
                    pendingAppOpenAt = 0L
                    maybeShowAppOpen(activity)
                } else if (activity !is MainActivity) {
                    pendingAppOpenAt = 0L
                }
            }
            override fun onActivityPaused(activity: Activity) {
                if (resumedActivityRef?.get() === activity)
                    resumedActivityRef = null
            }
            override fun onActivityStopped(activity: Activity) {
                startedActivities = maxOf(0, startedActivities - 1)
                if (startedActivities == 0) backgroundAt = System.currentTimeMillis()
            }
            override fun onActivitySaveInstanceState(a: Activity, b: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {
                if (activeActivity === activity) setActiveActivity(null)
                if (resumedActivityRef?.get() === activity)
                    resumedActivityRef = null
            }
        })
    }

    private fun maybeShowAppOpen(activity: Activity) {
        if (BuildConfig.ADIVERY_APP_OPEN.isBlank() || showingAd) return
        if (System.currentTimeMillis() - backgroundAt < APP_OPEN_AWAY_MS) return
        if (!dailyCapOk(activity, "app_open", 2)) return
        if (runCatching { Adivery.isLoaded(BuildConfig.ADIVERY_APP_OPEN) }.getOrDefault(false)) {
            showingAd = true; setActiveActivity(activity)
            runCatching { Adivery.showAppOpenAd(activity, BuildConfig.ADIVERY_APP_OPEN) }
                .onSuccess { bumpDaily(activity, "app_open") }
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
                    // Do not retry forever on a destroyed activity:
                    // that leaked the activity and kept loading ads
                    // for a screen that no longer exists.
                    if (!activity.isFinishing && !activity.isDestroyed)
                        handler.postDelayed({
                            if (!activity.isFinishing && !activity.isDestroyed)
                                loadBanner(activity, container)
                        }, 30_000L)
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
        // Persist the reward even if the activity that earned it
        // was recreated while the ad was showing.
        (appContext ?: activeActivity)
            ?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()
            ?.putLong("banner_hidden_until", System.currentTimeMillis() + BANNER_HIDE_MS)?.apply()
        val activity = activeActivity
        if (activity == null || (!activity.isFinishing && !activity.isDestroyed))
            cb?.invoke()
    }

    private fun registerPlayerOpen(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val count = prefs.getInt(OPEN_COUNT, 0) + 1
        if (count >= SHOW_AFTER_OPENS) {
            prefs.edit().putInt(OPEN_COUNT, 0).apply()
            handler.postDelayed({
                // Not if the user already left/backgrounded the
                // player within the delay.
                if (!activity.isFinishing && !activity.isDestroyed && !showingAd &&
                    resumedActivityRef?.get() === activity)
                    showInterstitial(activity)
            }, 900L)
        } else prefs.edit().putInt(OPEN_COUNT, count).apply()
    }

    private fun prepareAll(activity: Activity?) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) return
        prepareInterstitial(activity); prepareRewarded(activity)
    }

    fun prepareInterstitial(activity: Activity) {
        if (BuildConfig.ADIVERY_INTERSTITIAL.isNotBlank())
            runCatching { Adivery.prepareInterstitialAd(activity, BuildConfig.ADIVERY_INTERSTITIAL) }
        if (!tapsellInitialized || !tapsellInterstitialId.isNullOrBlank() ||
            BuildConfig.TAPSELL_INTERSTITIAL.isBlank()) return
        runCatching {
            TapsellPlus.requestInterstitialAd(activity, BuildConfig.TAPSELL_INTERSTITIAL,
                object : AdRequestCallback() {
                    override fun response(adModel: TapsellPlusAdModel) { tapsellInterstitialId = adModel.responseId }
                    override fun error(message: String) { Log.w(TAG, "Tapsell interstitial: $message") }
                })
        }
    }

    fun prepareRewarded(activity: Activity) {
        if (BuildConfig.ADIVERY_REWARDED.isNotBlank())
            runCatching { Adivery.prepareRewardedAd(activity, BuildConfig.ADIVERY_REWARDED) }
        if (!tapsellInitialized || !tapsellRewardedId.isNullOrBlank() ||
            BuildConfig.TAPSELL_REWARDED.isBlank()) return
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
        if (BuildConfig.ADIVERY_INTERSTITIAL.isNotBlank() &&
            runCatching { Adivery.isLoaded(BuildConfig.ADIVERY_INTERSTITIAL) }.getOrDefault(false)) {
            pausePlayer(activity); showingAd = true; setActiveActivity(activity); rewardCallback = null
            bumpDaily(activity, "interstitial")
            runCatching { Adivery.showAd(BuildConfig.ADIVERY_INTERSTITIAL) }
                // Cap already counted above; the fallback must not
                // count the same impression a second time.
                .onFailure { finishAd(); showTapsellInterstitial(activity, alreadyCounted = true) }
            return
        }
        prepareInterstitial(activity)
        showTapsellInterstitial(activity)
    }

    private fun showTapsellInterstitial(activity: Activity, alreadyCounted: Boolean = false) {
        val id = tapsellInterstitialId
        if (id.isNullOrBlank()) return
        pausePlayer(activity); showingAd = true; setActiveActivity(activity)
        if (!alreadyCounted) bumpDaily(activity, "interstitial")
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
        if (BuildConfig.ADIVERY_REWARDED.isNotBlank() &&
            runCatching { Adivery.isLoaded(BuildConfig.ADIVERY_REWARDED) }.getOrDefault(false)) {
            pausePlayer(activity); showingAd = true; setActiveActivity(activity); rewardCallback = onRewarded
            runCatching { Adivery.showAd(BuildConfig.ADIVERY_REWARDED) }
                .onFailure {
                    // finishAd() also resumes the paused player and
                    // clears the stale reward callback; the old code
                    // left the video paused if no fallback was ready.
                    finishAd(); showTapsellRewarded(activity, onRewarded)
                }
            return
        }
        prepareRewarded(activity)
        if (!showTapsellRewarded(activity, onRewarded)) {
            // Nothing loaded yet: tell the user instead of silently
            // doing nothing on tap.
            Toast.makeText(activity, "تبلیغ آماده نیست، کمی بعد دوباره تلاش کنید.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showTapsellRewarded(activity: Activity, onRewarded: () -> Unit): Boolean {
        val id = tapsellRewardedId
        if (id.isNullOrBlank()) return false
        pausePlayer(activity); showingAd = true; setActiveActivity(activity)
        var earned = false
        var closed = false
        var granted = false
        fun grantOnce() {
            if (!granted) { granted = true; grantReward(onRewarded) }
        }
        runCatching {
            TapsellAdShowListener.showRewarded(activity, id,
                { },
                {
                    closed = true
                    tapsellRewardedId = null; finishAd()
                    if (earned) grantOnce()
                    prepareRewarded(activity)
                },
                {
                    earned = true
                    // Some SDK versions deliver onRewarded after
                    // onClosed; the reward must not be lost then.
                    if (closed) grantOnce()
                },
                { tapsellRewardedId = null; finishAd(); prepareRewarded(activity) })
        }.onFailure { tapsellRewardedId = null; finishAd() }
        return true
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
        // If the window has not regained focus yet, leave
        // wasPlayingBeforeWindowFocusLoss set: PlayerActivity's
        // onWindowFocusChanged resumes playback when focus returns.
        // Playing here would start audio in the background.
        if (!activity.hasWindowFocus()) return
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

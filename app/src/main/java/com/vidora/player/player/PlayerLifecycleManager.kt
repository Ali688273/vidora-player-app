package com.vidora.player

import android.app.PictureInPictureParams
import android.content.ComponentName
import android.media.AudioManager
import android.os.Build
import android.util.Rational

import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

internal fun PlayerActivity.connectToPlaybackService() {

    /*
     * کلیدهای فیزیکی صدا در صفحه پخش باید روی Media باشند.
     * خود Vidora همچنان player.volume را برای ولوم داخلی نگه می‌دارد.
     */
    setVolumeControlStream(
        AudioManager.STREAM_MUSIC
    )

    val sessionToken =
        SessionToken(
            this,
            ComponentName(
                this,
                PlaybackService::class.java
            )
        )

    controllerFuture =
        MediaController.Builder(
            this,
            sessionToken
        ).buildAsync()

    controllerFuture?.addListener({

        try {

            val controller =
                controllerFuture?.get()
                    ?: return@addListener

            // اگر کاربر قبل از اتصال سرویس خارج شده، پخش شروع نشود و
            // Activity بسته‌شده دوباره زنده نشود.
            if (isExitingPlayer || isFinishing || isDestroyed) {
                MediaController.releaseFuture(controllerFuture!!)
                return@addListener
            }

            player =
                controller

            controller.addListener(
                playbackListener
            )

            playerView.player =
                controller

            VidoraAudioRouteManager.register(
                this
            )

            initializePlayer()

            updatePauseButton()
            updateCenterPlayButton()
            updateProgress()

            applyAspectMode()

            showPlayerControlsTemporarily()

        } catch (_: Exception) {

            showTemporaryMessage(
                p(
                    "خطا در اتصال پخش‌کننده",
                    "Player connection error."
                )
            )
        }

    }, ContextCompat.getMainExecutor(this))
}

/**
 * هنگام خروج از Player فقط پخش را متوقف می‌کنیم.
 *
 * قبلاً clearMediaItems() اجرا می‌شد که باعث می‌شد
 * قبل از بسته‌شدن Activity تصویر ویدئو به ابتدای آن
 * برگردد و کاربر احساس کند Back ویدئو را Reset کرده است.
 */
internal fun PlayerActivity.stopPlaybackCompletely() {

    val currentPlayer =
        player ?: return

    try {
        currentPlayer.pause()
    } catch (_: Exception) {
    }

    wasPlayingBeforePause =
        false

    wasPlayingBeforeWindowFocusLoss =
        false
}

internal fun PlayerActivity.exitPlayer() {

    if (isExitingPlayer) {
        return
    }

    isExitingPlayer =
        true

    wasPlayingBeforePause =
        false

    wasPlayingBeforeWindowFocusLoss =
        false

    enteringPictureInPicture =
        false

    /*
     * قبل از هرگونه توقف، موقعیت فعلی ذخیره می‌شود.
     */
    savePosition()

    playbackAutoSaveManager.stop()

    VidoraAudioRouteManager.unregister(
        this
    )

    saveDisplaySettings()

    progressHandler.removeCallbacks(
        progressRunnable
    )

    controlsHandler.removeCallbacksAndMessages(null)
    sleepHandler.removeCallbacksAndMessages(null)
    sleepTimerRunnable = null

    stopPlaybackCompletely()

    /*
     * MediaItem را پاک نمی‌کنیم.
     * فقط View را از Player جدا می‌کنیم و Activity را می‌بندیم.
     */
    playerView.player =
        null

    finish()
}

internal fun PlayerActivity.enterPictureInPictureModeIfPossible() {

    if (
        Build.VERSION.SDK_INT <
        Build.VERSION_CODES.O ||
        !packageManager.hasSystemFeature(
            android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE
        )
    ) {
        return
    }

    if (isInPictureInPictureMode) {
        return
    }

    if (isExitingPlayer) {
        return
    }

    enteringPictureInPicture =
        true

    val videoSize = player?.videoSize
    val aspect = if (
        videoSize != null && videoSize.width > 0 && videoSize.height > 0 &&
        videoSize.width.toFloat() / videoSize.height in 0.42f..2.39f
    ) {
        Rational(videoSize.width, videoSize.height)
    } else {
        Rational(16, 9)
    }
    val params =
        PictureInPictureParams.Builder()
            .setAspectRatio(aspect)
            .build()

    try {

        enterPictureInPictureMode(
            params
        )

    } catch (_: Exception) {

        enteringPictureInPicture =
            false
    }
}

internal fun PlayerActivity.handlePlayerPause() {

    playbackAutoSaveManager.saveNow()

    savePosition()

    saveDisplaySettings()

    val currentPlayer =
        player

    // پخش پس‌زمینه صدا روشن است: با رفتن به پس‌زمینه متوقف نمی‌شود.
    // خروج صریح با بازگشت همچنان در exitPlayer متوقف می‌کند.
    if (
        isBackgroundAudioEnabled() &&
        !isExitingPlayer &&
        currentPlayer != null &&
        currentPlayer.isPlaying
    ) {
        wasPlayingBeforePause = false
        return
    }

    // پرچم قدیمی نباید ویدئویی را که کاربر خودش متوقف کرده دوباره پخش کند.
    wasPlayingBeforePause =
        currentPlayer != null &&
            currentPlayer.isPlaying &&
            !isInPictureInPictureMode &&
            !enteringPictureInPicture

    if (wasPlayingBeforePause && currentPlayer != null) {
        currentPlayer.pause()

        updatePauseButton()
        updateCenterPlayButton()
    }
}

internal fun PlayerActivity.handlePlayerResume() {

    loadSavedDisplaySettings()

    // جهت انتخابی کاربر بعد از برگشت از پس‌زمینه/PiP حفظ می‌شود.
    applyOrientationMode(
        orientationMode,
        announce = false
    )

    // قبل از اتصال سرویس، player خالی است و نباید مسیر صدا بازنویسی شود.
    // صدای صفر کاربر هم هرگز اینجا بالا برده نمی‌شود.
    if (player != null) {
        VidoraAudioRouteManager.applyCurrentRouteVolume(
            this
        )
    }
    if (PlaybackSettings.keepScreenOn(this)) {
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    (playerView as? VidoraPlayerView)?.refreshKeepScreenOn()

    if (
        isExitingPlayer ||
        enteringPictureInPicture
    ) {
        return
    }

    val currentPlayer =
        player

    if (
        wasPlayingBeforePause &&
        currentPlayer != null
    ) {

        currentPlayer.play()

        wasPlayingBeforePause =
            false

        updatePauseButton()
        updateCenterPlayButton()
    }

    if (!isLocked) {

        showPlayerControlsTemporarily()

    } else {

        lockedOverlay.visibility =
            android.view.View.VISIBLE

        lockedOverlay.bringToFront()
    }
}

internal fun PlayerActivity.handlePlayerStop() {

    playbackAutoSaveManager.saveNow()

    savePosition()

    saveDisplaySettings()
}

internal fun PlayerActivity.handlePlayerDestroy() {

    progressHandler.removeCallbacksAndMessages(null)

    controlsHandler.removeCallbacksAndMessages(null)

    sleepHandler.removeCallbacksAndMessages(null)

    sleepTimerRunnable =
        null

    VidoraAudioRouteManager.unregister(
        this
    )

    if (!isExitingPlayer) {

        playbackAutoSaveManager.release()

        savePosition()

        saveDisplaySettings()

    } else {

        playbackAutoSaveManager.stop()
    }

    player?.removeListener(
        playbackListener
    )

    playerView.player =
        null

    controllerFuture?.let {
        MediaController.releaseFuture(it)
    }

    controllerFuture =
        null

    player =
        null
}

package com.vidora.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.media3.cast.CastPlayer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    private var localPlayer: ExoPlayer? = null
    private val audioSyncProcessor = AudioSyncProcessor()
    private val audioSyncReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            audioSyncProcessor.setOffset(intent?.getLongExtra("offset", 0L) ?: 0L)
        }
    }

    override fun onCreate() {
        super.onCreate()

        val audioAttributes =
            AudioAttributes.Builder()
                .setUsage(
                    C.USAGE_MEDIA
                )
                .setContentType(
                    C.AUDIO_CONTENT_TYPE_MOVIE
                )
                .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setAudioProcessorChain(
                        DefaultAudioSink.DefaultAudioProcessorChain(audioSyncProcessor)
                    )
                    .build()
            }
        }
        val player =
            ExoPlayer.Builder(this, renderersFactory)
                .setAudioAttributes(
                    audioAttributes,
                    true
                )
                .setHandleAudioBecomingNoisy(
                    true
                )
                .build()

        localPlayer =
            player
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                val uri = mediaItem?.localConfiguration?.uri
                audioSyncProcessor.setOffset(
                    if (uri != null) AudioSyncManager.getOffset(this@PlaybackService, uri) else 0L
                )
            }
        })
        val filter = IntentFilter(AudioSyncManager.actionChanged())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(audioSyncReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(audioSyncReceiver, filter)
        }

        // نبود Cast روی بعضی دستگاه‌ها نباید کل پخش را کرش کند.
        val sessionPlayer = try {
            CastPlayer.Builder(this)
                .setLocalPlayer(player)
                .build()
        } catch (_: Exception) {
            player
        }

        mediaSession =
            MediaSession.Builder(
                this,
                sessionPlayer
            )
                .setId(
                    "VidoraPlayerSession"
                )
                .build()
    }

    override fun onGetSession(
        controllerInfo:
            MediaSession.ControllerInfo
    ): MediaSession? {

        return mediaSession
    }

    override fun onTaskRemoved(
        rootIntent: Intent?
    ) {
        // بستن برنامه از Recents وقتی پخش متوقف است، سرویس و اعلان
        // را نگه نمی‌دارد؛ پخش پس‌زمینه در حال اجرا ادامه پیدا می‌کند.
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady ||
            player.playbackState == androidx.media3.common.Player.STATE_ENDED ||
            player.playbackState == androidx.media3.common.Player.STATE_IDLE
        ) {
            stopSelf()
        }
        super.onTaskRemoved(
            rootIntent
        )
    }

    override fun onDestroy() {
        try { unregisterReceiver(audioSyncReceiver) } catch (_: Exception) { }

        mediaSession?.run {
            release()
            try {
                player.release()
            } catch (_: Exception) {
            }
        }

        mediaSession = null

        // CastPlayer پخش‌کننده محلی را آزاد می‌کند؛ این فقط برای مسیر
        // بدون Cast و آزادسازی دوباره بی‌خطر است.
        try {
            localPlayer?.release()
        } catch (_: Exception) {
        }
        localPlayer = null

        super.onDestroy()
    }
}

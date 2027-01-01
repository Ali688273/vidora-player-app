package com.vidora.player

import android.content.Context
import android.util.AttributeSet
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.CaptionStyleCompat

@UnstableApi
class VidoraPlayerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : PlayerView(
    context,
    attrs,
    defStyleAttr
) {

    init {

        keepScreenOn = PlaybackSettings.keepScreenOn(context)

        controllerAutoShow = true

        controllerHideOnTouch = true

        controllerShowTimeoutMs =
            3500

        subtitleView?.apply {

            setApplyEmbeddedStyles(
                false
            )

            setApplyEmbeddedFontSizes(
                false
            )

            setStyle(
                CaptionStyleCompat.DEFAULT
            )

            applySettings()
        }
    }

    private fun applySettings() {

        // اندازه، رنگ، پس‌زمینه، ضخامت و جای زیرنویس از تنظیمات واقعی خوانده می‌شود.
        subtitleView?.let { view ->
            SubtitleAppearance.apply(
                context,
                view
            )
        }
    }

    fun refreshSubtitleSettings() {

        subtitleView?.apply {

            setApplyEmbeddedStyles(false)
            setApplyEmbeddedFontSizes(false)
            applySettings()

            invalidate()
        }
    }

    /** تنظیم «روشن ماندن صفحه» بعد از برگشت از تنظیمات هم اعمال شود. */
    fun refreshKeepScreenOn() {
        keepScreenOn = PlaybackSettings.keepScreenOn(context)
    }
}

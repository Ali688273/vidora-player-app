package com.vidora.player

import android.content.Context
import android.graphics.Typeface
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView

object SubtitleAppearance {

    fun apply(
        context: Context,
        subtitleView: SubtitleView
    ) {

        val ignoreEmbedded = context.getSharedPreferences(
            "vidora_player_preferences", Context.MODE_PRIVATE
        ).getBoolean("subtitle_ignore_embedded", true)
        subtitleView.setApplyEmbeddedStyles(!ignoreEmbedded)
        subtitleView.setApplyEmbeddedFontSizes(!ignoreEmbedded)

        subtitleView.setFractionalTextSize(
            SubtitleSettings.getSize(
                context
            )
        )

        // جای عمودی: ۹۰ یعنی نزدیک پایین؛ کمتر یعنی بالاتر.
        val position =
            SubtitleSettings.getPosition(
                context
            )

        subtitleView.setBottomPaddingFraction(
            ((100 - position) / 100f * 0.4f)
                .coerceIn(0f, 0.4f)
        )

        subtitleView.setStyle(
            CaptionStyleCompat(
                SubtitleSettings.getColor(
                    context
                ),
                if (
                    SubtitleSettings.useBackground(
                        context
                    )
                ) {
                    0xB0000000.toInt()
                } else {
                    0x00000000
                },
                0x00000000,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                0xFF000000.toInt(),
                if (
                    SubtitleSettings.bold(
                        context
                    )
                ) {
                    Typeface.DEFAULT_BOLD
                } else {
                    null
                }
            )
        )
    }
}

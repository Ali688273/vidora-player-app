package com.vidora.player

import android.content.Context
import android.net.Uri

/**
 * Per-video subtitle delay.
 *
 * This used to keep its own preferences file, separate from
 * [SubtitleSyncManager], so a delay set through one was invisible to
 * the other. It now delegates to SubtitleSyncManager and migrates any
 * value left in the old file on first read.
 */
object SubtitleDelayManager {

    private const val LEGACY_PREFS =
        "vidora_subtitle_delay"

    private fun legacyKey(
        uri: Uri
    ): String {
        return "delay_${uri}"
    }

    fun get(
        context: Context,
        uri: Uri
    ): Long {

        if (SubtitleSyncManager.hasOffset(context, uri)) {
            return SubtitleSyncManager.getOffset(context, uri)
        }

        val legacyPrefs = context.getSharedPreferences(
            LEGACY_PREFS,
            Context.MODE_PRIVATE
        )

        if (!legacyPrefs.contains(legacyKey(uri))) {
            return 0L
        }

        val legacyValue = legacyPrefs
            .getLong(legacyKey(uri), 0L)
            .coerceIn(-10_000L, 10_000L)

        SubtitleSyncManager.setOffset(context, uri, legacyValue)
        legacyPrefs.edit().remove(legacyKey(uri)).apply()

        return legacyValue
    }

    fun set(
        context: Context,
        uri: Uri,
        value: Long
    ) {
        SubtitleSyncManager.setOffset(context, uri, value)
    }

    fun increase(
        context: Context,
        uri: Uri,
        step: Long = 250L
    ): Long {

        val value =
            (get(context, uri) + step)
                .coerceIn(-10_000L, 10_000L)

        set(context, uri, value)

        return value
    }

    fun decrease(
        context: Context,
        uri: Uri,
        step: Long = 250L
    ): Long {

        val value =
            (get(context, uri) - step)
                .coerceIn(-10_000L, 10_000L)

        set(context, uri, value)

        return value
    }

    fun reset(
        context: Context,
        uri: Uri
    ) {
        SubtitleSyncManager.reset(context, uri)
        context.getSharedPreferences(
            LEGACY_PREFS,
            Context.MODE_PRIVATE
        ).edit().remove(legacyKey(uri)).apply()
    }
}

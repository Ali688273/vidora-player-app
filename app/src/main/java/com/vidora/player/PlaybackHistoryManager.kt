package com.vidora.player

import android.content.Context
import android.net.Uri

object PlaybackHistoryManager {

    private const val PREFS_NAME = "vidora_playback_history"

    private const val KEY_PREFIX = "history_"

    // A video watched to (nearly) the end is finished: keeping its
    // position made "continue watching" list it forever and made
    // resume seek straight to the end.
    private const val FINISHED_REMAINING_MS = 5_000L
    private const val FINISHED_PERCENT = 97

    private fun key(uri: Uri): String {
        return KEY_PREFIX + uri.toString()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    fun save(
        context: Context,
        uri: Uri,
        position: Long,
        duration: Long
    ) {
        if (position <= 0L) return

        // ExoPlayer reports C.TIME_UNSET (a huge negative) for
        // unknown/live durations; storing it broke progress percent.
        val safeDuration = if (duration > 0L) duration else 0L

        if (safeDuration > 0L && isFinished(position, safeDuration)) {
            clear(context, uri)
            return
        }

        val editor = prefs(context).edit()
            .putLong(key(uri), position)
            .putLong("${key(uri)}_updated", System.currentTimeMillis())

        if (safeDuration > 0L) {
            editor.putLong("${key(uri)}_duration", safeDuration)
        }

        editor.apply()
    }

    private fun isFinished(position: Long, duration: Long): Boolean {
        if (position >= duration) return true
        if (duration - position <= FINISHED_REMAINING_MS) return true
        return position * 100L / duration >= FINISHED_PERCENT
    }

    fun getPosition(
        context: Context,
        uri: Uri
    ): Long {
        val position = prefs(context).getLong(key(uri), 0L)
        if (position <= 0L) return 0L

        // Entries saved before the finished-check existed can point
        // at/past the end; do not resume into an instantly-ended video.
        val duration = getDuration(context, uri)
        if (duration > 0L && isFinished(position, duration)) return 0L

        return position
    }

    fun getDuration(
        context: Context,
        uri: Uri
    ): Long {
        return prefs(context)
            .getLong("${key(uri)}_duration", 0L)
            .coerceAtLeast(0L)
    }

    /** When this video was last watched; 0 for entries saved before this existed. */
    fun getUpdatedAt(
        context: Context,
        uri: Uri
    ): Long {
        return prefs(context).getLong("${key(uri)}_updated", 0L)
    }

    fun getProgressPercent(
        context: Context,
        uri: Uri
    ): Int {
        val position = getPosition(context, uri)
        val duration = getDuration(context, uri)

        if (position <= 0L || duration <= 0L) {
            return 0
        }

        return ((position.toDouble() / duration.toDouble()) * 100.0)
            .toInt()
            .coerceIn(0, 100)
    }

    fun clear(
        context: Context,
        uri: Uri
    ) {
        prefs(context)
            .edit()
            .remove(key(uri))
            .remove("${key(uri)}_duration")
            .remove("${key(uri)}_updated")
            .apply()
    }
}

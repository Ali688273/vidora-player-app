package com.vidora.player

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single source of truth for playlists.
 *
 * PlaylistManager (settings) and PlaylistVideoManager (add-to-playlist
 * dialog) used to share the same preferences key with two incompatible
 * formats (array of objects vs. array of names), so creating a playlist
 * in one place made the other place read an empty list and then overwrite
 * it. Both now go through this object. The old name-only format, whose
 * videos lived under "playlist_<name.hashCode()>" keys, is migrated on
 * read: names and their videos are preserved and rewritten in the
 * canonical object format on the next save.
 */
object PlaylistManager {

    private const val PREFS = "vidora_playlists"
    private const val KEY_PLAYLISTS = "playlists"

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        )

    data class Playlist(
        val name: String,
        val videos: List<String>
    )

    @Synchronized
    fun getPlaylists(
        context: Context
    ): List<Playlist> {

        val prefs = preferences(context)
        val raw = prefs.getString(KEY_PLAYLISTS, null)
            ?: return emptyList()

        return try {

            val array = JSONArray(raw)
            val result = mutableListOf<Playlist>()
            val seenNames = mutableSetOf<String>()

            for (i in 0 until array.length()) {

                // One malformed entry must not wipe the whole list
                // (the old getJSONObject/getString threw, the catch
                // returned empty, and the next create overwrote all).
                val objectValue = array.optJSONObject(i)
                val legacyName = array.optString(i)

                val name: String
                val videos: List<String>

                if (objectValue != null) {
                    name = objectValue.optString("name").trim()
                    val videosArray =
                        objectValue.optJSONArray("videos") ?: JSONArray()
                    videos = buildList {
                        for (j in 0 until videosArray.length()) {
                            val value = videosArray.optString(j)
                            if (value.isNotBlank()) add(value)
                        }
                    }.distinct()
                } else if (legacyName.isNotBlank()) {
                    // Legacy PlaylistVideoManager format: name only,
                    // videos under a separate hash-based key.
                    name = legacyName.trim()
                    videos = legacyVideos(prefs, name)
                } else {
                    continue
                }

                if (name.isBlank()) continue
                if (!seenNames.add(name.lowercase(java.util.Locale.ROOT))) continue

                result.add(Playlist(name = name, videos = videos))
            }

            result

        } catch (_: Exception) {

            emptyList()
        }
    }

    private fun legacyVideos(
        prefs: android.content.SharedPreferences,
        name: String
    ): List<String> {

        val raw = prefs.getString("playlist_" + name.hashCode(), null)
            ?: return emptyList()

        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val value = array.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    private fun savePlaylists(
        context: Context,
        playlists: List<Playlist>
    ) {

        val array = JSONArray()

        playlists.forEach { playlist ->

            val videos = JSONArray()
            playlist.videos.distinct().forEach { videos.put(it) }

            array.put(
                JSONObject()
                    .put("name", playlist.name)
                    .put("videos", videos)
            )
        }

        val editor = preferences(context).edit()
            .putString(KEY_PLAYLISTS, array.toString())

        // Drop migrated legacy per-playlist keys so stale videos
        // cannot resurrect if a playlist is deleted and recreated.
        playlists.forEach { playlist ->
            editor.remove("playlist_" + playlist.name.hashCode())
        }

        editor.apply()
    }

    @Synchronized
    fun create(
        context: Context,
        name: String
    ): Boolean {

        val cleanName = name.trim()

        if (cleanName.isBlank()) {
            return false
        }

        val playlists = getPlaylists(context).toMutableList()

        if (
            playlists.any {
                it.name.equals(cleanName, ignoreCase = true)
            }
        ) {
            return false
        }

        playlists.add(
            Playlist(
                name = cleanName,
                videos = emptyList()
            )
        )

        savePlaylists(context, playlists)

        return true
    }

    @Synchronized
    fun delete(
        context: Context,
        name: String
    ) {

        val playlists = getPlaylists(context)
            .filterNot {
                it.name.equals(name, ignoreCase = true)
            }

        savePlaylists(context, playlists)

        // Also clear any not-yet-migrated legacy key for this name.
        preferences(context).edit()
            .remove("playlist_" + name.hashCode())
            .apply()
    }

    @Synchronized
    fun rename(
        context: Context,
        oldName: String,
        newName: String
    ): Boolean {

        val cleanName = newName.trim()

        if (cleanName.isBlank()) {
            return false
        }

        val playlists = getPlaylists(context).toMutableList()
        val index = playlists.indexOfFirst {
            it.name.equals(oldName, ignoreCase = true)
        }

        if (index < 0) {
            return false
        }

        if (
            playlists.any {
                !it.name.equals(oldName, ignoreCase = true) &&
                    it.name.equals(cleanName, ignoreCase = true)
            }
        ) {
            return false
        }

        // Renaming to the same name (or only changing letter case)
        // must keep the videos; the old hash-key code deleted them.
        playlists[index] = playlists[index].copy(name = cleanName)
        savePlaylists(context, playlists)

        return true
    }

    @Synchronized
    fun addVideo(
        context: Context,
        playlistName: String,
        uri: Uri
    ): Boolean {

        val playlists = getPlaylists(context).toMutableList()

        val index = playlists.indexOfFirst {
            it.name.equals(playlistName, ignoreCase = true)
        }

        if (index < 0) {
            return false
        }

        val playlist = playlists[index]
        val uriString = uri.toString()

        if (playlist.videos.contains(uriString)) {
            return false
        }

        playlists[index] = playlist.copy(
            videos = playlist.videos + uriString
        )

        savePlaylists(context, playlists)

        return true
    }

    @Synchronized
    fun removeVideo(
        context: Context,
        playlistName: String,
        uri: Uri
    ) {

        val playlists = getPlaylists(context).toMutableList()

        val index = playlists.indexOfFirst {
            it.name.equals(playlistName, ignoreCase = true)
        }

        if (index < 0) {
            return
        }

        val playlist = playlists[index]

        playlists[index] = playlist.copy(
            videos = playlist.videos.filterNot {
                it == uri.toString()
            }
        )

        savePlaylists(context, playlists)
    }
}

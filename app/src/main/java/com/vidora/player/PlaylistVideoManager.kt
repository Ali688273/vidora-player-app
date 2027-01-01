package com.vidora.player

import android.content.Context
import android.net.Uri

/**
 * Name-based facade over [PlaylistManager].
 *
 * This used to keep its own incompatible copy of the playlist list in
 * the same preferences key as PlaylistManager, so the settings screen
 * and the add-to-playlist dialog overwrote each other's playlists.
 * It now delegates, keeping the exact same public API for callers.
 */
object PlaylistVideoManager {

    fun getPlaylists(context: Context): List<String> {
        return PlaylistManager.getPlaylists(context).map { it.name }
    }

    fun createPlaylist(
        context: Context,
        name: String
    ): Boolean {
        return PlaylistManager.create(context, name)
    }

    fun deletePlaylist(
        context: Context,
        name: String
    ) {
        PlaylistManager.delete(context, name)
    }

    fun renamePlaylist(
        context: Context,
        oldName: String,
        newName: String
    ): Boolean {
        return PlaylistManager.rename(context, oldName, newName)
    }

    fun addVideo(
        context: Context,
        playlistName: String,
        uri: Uri
    ): Boolean {
        return PlaylistManager.addVideo(context, playlistName, uri)
    }

    fun removeVideo(
        context: Context,
        playlistName: String,
        uri: Uri
    ) {
        PlaylistManager.removeVideo(context, playlistName, uri)
    }

    fun getVideos(
        context: Context,
        playlistName: String
    ): List<String> {
        return PlaylistManager.getPlaylists(context)
            .firstOrNull {
                it.name.equals(playlistName, ignoreCase = true)
            }
            ?.videos
            ?: emptyList()
    }

    fun containsVideo(
        context: Context,
        playlistName: String,
        uri: Uri
    ): Boolean {
        return getVideos(context, playlistName)
            .contains(uri.toString())
    }
}

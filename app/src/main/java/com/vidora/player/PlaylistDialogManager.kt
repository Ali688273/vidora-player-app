package com.vidora.player

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.EditText
import android.widget.LinearLayout

object PlaylistDialogManager {

    private fun t(context: Context, text: String): String =
        VidoraTextTranslator.translate(context, text)

    // Showing a dialog on a finishing/destroyed activity crashes
    // with BadTokenException (e.g. double-tap + back).
    private fun canShow(context: Context): Boolean {
        return context !is Activity ||
            (!context.isFinishing && !context.isDestroyed)
    }

    fun showAddToPlaylistDialog(
        context: Context,
        videoUri: Uri
    ) {

        if (!canShow(context)) return

        val playlists =
            PlaylistVideoManager.getPlaylists(context)

        if (playlists.isEmpty()) {

            showCreatePlaylistDialog(
                context,
                videoUri
            )

            return
        }

        val names =
            playlists.toTypedArray()

        AlertDialog.Builder(context)
            .setTitle(t(context, "افزودن به پلی‌لیست"))
            .setItems(names) { _, which ->

                val name =
                    names[which]

                val added =
                    PlaylistVideoManager.addVideo(
                        context,
                        name,
                        videoUri
                    )

                AlertDialog.Builder(context)
                    .setMessage(
                        if (added) {
                            "ویدئو به «$name» اضافه شد."
                        } else {
                            "این ویدئو قبلاً در «$name» وجود دارد."
                        }
                    )
                    .setPositiveButton(
                        t(context, "باشه"),
                        null
                    )
                    .show()
            }
            .setNeutralButton(
                t(context, "مدیریت پلی‌لیست‌ها")
            ) { _, _ ->

                showManagePlaylistsDialog(
                    context
                )
            }
            .setNegativeButton(
                t(context, "پلی‌لیست جدید")
            ) { _, _ ->

                showCreatePlaylistDialog(
                    context,
                    videoUri
                )
            }
            .show()
    }

    private fun showCreatePlaylistDialog(
        context: Context,
        videoUri: Uri
    ) {

        val input =
            EditText(context).apply {
                hint = t(context, "نام پلی‌لیست")
                setSingleLine(true)
            }

        val container =
            LinearLayout(context).apply {

                orientation =
                    LinearLayout.VERTICAL

                val padding =
                    (
                        24 *
                            resources.displayMetrics.density
                        ).toInt()

                setPadding(
                    padding,
                    0,
                    padding,
                    0
                )

                addView(input)
            }

        val dialog =
            AlertDialog.Builder(context)
                .setTitle(t(context, "پلی‌لیست جدید"))
                .setView(container)
                .setNegativeButton(
                    t(context, "لغو"),
                    null
                )
                .setPositiveButton(
                    t(context, "ساختن"),
                    null
                )
                .create()

        dialog.setOnShowListener {

            dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
            ).setOnClickListener {

                val name =
                    input.text
                        .toString()
                        .trim()

                if (name.isEmpty()) {

                    input.error =
                        t(context, "نام پلی‌لیست را وارد کنید.")

                    return@setOnClickListener
                }

                val created =
                    PlaylistVideoManager.createPlaylist(
                        context,
                        name
                    )

                if (!created) {

                    input.error =
                        t(context, "این نام قبلاً استفاده شده است.")

                    return@setOnClickListener
                }

                PlaylistVideoManager.addVideo(
                    context,
                    name,
                    videoUri
                )

                dialog.dismiss()

                AlertDialog.Builder(context)
                    .setMessage(
                        "پلی‌لیست «$name» ساخته شد و ویدئو به آن اضافه شد."
                    )
                    .setPositiveButton(
                        t(context, "باشه"),
                        null
                    )
                    .show()
            }
        }

        dialog.show()
    }

    fun showManagePlaylistsDialog(
        context: Context
    ) {

        if (!canShow(context)) return

        val playlists =
            PlaylistVideoManager.getPlaylists(context)

        if (playlists.isEmpty()) {

            AlertDialog.Builder(context)
                .setTitle(t(context, "پلی‌لیست‌ها"))
                .setMessage(
                    t(context, "هنوز پلی‌لیستی ساخته نشده است.")
                )
                .setPositiveButton(
                    t(context, "باشه"),
                    null
                )
                .show()

            return
        }

        val names =
            playlists.toTypedArray()

        AlertDialog.Builder(context)
            .setTitle(t(context, "پلی‌لیست‌ها"))
            .setItems(names) { _, which ->

                showPlaylistActionsDialog(
                    context,
                    names[which]
                )
            }
            .setNegativeButton(
                t(context, "بستن"),
                null
            )
            .show()
    }

    private fun showPlaylistActionsDialog(
        context: Context,
        playlistName: String
    ) {

        val videos =
            PlaylistVideoManager.getVideos(
                context,
                playlistName
            )

        val actions =
            if (videos.isEmpty()) {

                arrayOf(
                    t(context, "تغییر نام"),
                    t(context, "حذف پلی‌لیست")
                )

            } else {

                arrayOf(
                    t(context, "پخش ویدئوها"),
                    t(context, "نمایش ویدئوها"),
                    t(context, "تغییر نام"),
                    t(context, "حذف پلی‌لیست")
                )
            }

        AlertDialog.Builder(context)
            .setTitle(
                "$playlistName (${videos.size})"
            )
            .setItems(actions) { _, which ->

                if (videos.isEmpty()) {

                    when (which) {

                        0 ->
                            showRenameDialog(
                                context,
                                playlistName
                            )

                        1 ->
                            confirmDeletePlaylist(
                                context,
                                playlistName
                            )
                    }

                } else {

                    when (which) {

                        0 ->
                            playPlaylist(
                                context,
                                playlistName
                            )

                        1 ->
                            showPlaylistVideos(
                                context,
                                playlistName
                            )

                        2 ->
                            showRenameDialog(
                                context,
                                playlistName
                            )

                        3 ->
                            confirmDeletePlaylist(
                                context,
                                playlistName
                            )
                    }
                }
            }
            .show()
    }

    private fun playPlaylist(
        context: Context,
        playlistName: String
    ) {

        val videos =
            PlaylistVideoManager.getVideos(
                context,
                playlistName
            )

        if (videos.isEmpty()) {
            return
        }

        // "Play videos" used to open only the first one and leave
        // whatever queue was stored before, so next/previous and
        // autoplay went to unrelated videos.
        PlaybackQueueManager.setQueue(
            context,
            videos.map { Uri.parse(it) }
        )
        PlaybackQueueManager.setCurrentIndex(context, 0)

        val firstUri =
            Uri.parse(
                videos.first()
            )

        openVideo(
            context,
            firstUri
        )
    }

    private fun showPlaylistVideos(
        context: Context,
        playlistName: String
    ) {

        val videos =
            PlaylistVideoManager.getVideos(
                context,
                playlistName
            )

        if (videos.isEmpty()) {

            AlertDialog.Builder(context)
                .setTitle(playlistName)
                .setMessage(
                    t(context, "این پلی‌لیست خالی است.")
                )
                .setPositiveButton(
                    t(context, "باشه"),
                    null
                )
                .show()

            return
        }

        val names =
            videos.mapIndexed { index, value ->

                "${index + 1}. ${
                    getVideoDisplayName(
                        context,
                        Uri.parse(value)
                    )
                }"

            }.toTypedArray()

        AlertDialog.Builder(context)
            .setTitle(
                "$playlistName (${videos.size})"
            )
            .setItems(names) { _, which ->

                val uri =
                    Uri.parse(
                        videos[which]
                    )

                showVideoActions(
                    context,
                    playlistName,
                    uri
                )
            }
            .setNegativeButton(
                t(context, "بستن"),
                null
            )
            .show()
    }

    private fun showVideoActions(
        context: Context,
        playlistName: String,
        videoUri: Uri
    ) {

        val videoName =
            getVideoDisplayName(
                context,
                videoUri
            )

        val actions =
            arrayOf(
                t(context, "پخش"),
                t(context, "حذف از پلی‌لیست")
            )

        AlertDialog.Builder(context)
            .setTitle(videoName)
            .setItems(actions) { _, which ->

                when (which) {

                    0 ->
                        openVideo(
                            context,
                            videoUri
                        )

                    1 -> {

                        PlaylistVideoManager.removeVideo(
                            context,
                            playlistName,
                            videoUri
                        )

                        showPlaylistVideos(
                            context,
                            playlistName
                        )
                    }
                }
            }
            .show()
    }

    private fun showRenameDialog(
        context: Context,
        oldName: String
    ) {

        val input =
            EditText(context).apply {

                setText(oldName)
                setSingleLine(true)
                selectAll()
            }

        val dialog =
            AlertDialog.Builder(context)
                .setTitle(
                    t(context, "تغییر نام پلی‌لیست")
                )
                .setView(input)
                .setNegativeButton(
                    t(context, "لغو"),
                    null
                )
                .setPositiveButton(
                    t(context, "ذخیره"),
                    null
                )
                .create()

        dialog.setOnShowListener {

            dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
            ).setOnClickListener {

                val newName =
                    input.text
                        .toString()
                        .trim()

                if (newName.isEmpty()) {

                    input.error =
                        t(context, "نام پلی‌لیست را وارد کنید.")

                    return@setOnClickListener
                }

                val renamed =
                    PlaylistVideoManager.renamePlaylist(
                        context,
                        oldName,
                        newName
                    )

                if (!renamed) {

                    input.error =
                        t(context, "این نام قبلاً استفاده شده است.")

                    return@setOnClickListener
                }

                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun confirmDeletePlaylist(
        context: Context,
        playlistName: String
    ) {

        AlertDialog.Builder(context)
            .setTitle(
                t(context, "حذف پلی‌لیست")
            )
            .setMessage(
                "پلی‌لیست «$playlistName» حذف شود؟"
            )
            .setNegativeButton(
                t(context, "لغو"),
                null
            )
            .setPositiveButton(
                t(context, "حذف")
            ) { _, _ ->

                PlaylistVideoManager.deletePlaylist(
                    context,
                    playlistName
                )
            }
            .show()
    }

    private fun openVideo(
        context: Context,
        uri: Uri
    ) {

        val intent =
            Intent(
                context,
                PlayerActivity::class.java
            ).apply {

                putExtra(
                    PlayerActivity.EXTRA_VIDEO_URI,
                    uri.toString()
                )

                putExtra(
                    PlayerActivity.EXTRA_VIDEO_NAME,
                    getVideoDisplayName(
                        context,
                        uri
                    )
                )

                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }

        context.startActivity(intent)
    }

    private fun getVideoDisplayName(
        context: Context,
        uri: Uri
    ): String {

        return try {

            context.contentResolver.query(
                uri,
                arrayOf(
                    MediaStoreDisplayNameColumn
                ),
                null,
                null,
                null
            )?.use { cursor ->

                if (cursor.moveToFirst()) {

                    cursor.getString(0)
                        ?: uri.lastPathSegment
                        ?: "ویدئو"

                } else {

                    uri.lastPathSegment
                        ?: "ویدئو"
                }

            } ?: (
                uri.lastPathSegment
                    ?: "ویدئو"
                )

        } catch (_: Exception) {

            uri.lastPathSegment
                ?: "ویدئو"
        }
    }

    private const val MediaStoreDisplayNameColumn =
        android.provider.MediaStore.MediaColumns.DISPLAY_NAME
}

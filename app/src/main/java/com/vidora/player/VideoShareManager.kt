package com.vidora.player

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri

object VideoShareManager {

    fun share(
        context: Context,
        uri: Uri
    ): Boolean {
        val type = try {
            context.contentResolver.getType(uri)
        } catch (_: Exception) {
            null
        } ?: "video/*"

        val intent = Intent(Intent.ACTION_SEND).apply {
            this.type = type
            putExtra(Intent.EXTRA_STREAM, uri)
            // Without ClipData the read grant does not reliably
            // propagate to the receiving app for EXTRA_STREAM.
            clipData = ClipData.newUri(
                context.contentResolver,
                "video",
                uri
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(
            intent,
            context.getString(R.string.share_video)
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // startActivity from a non-Activity context crashes
            // without this flag.
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        return try {
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }
}

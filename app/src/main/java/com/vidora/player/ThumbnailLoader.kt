package com.vidora.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.widget.ImageView
import java.lang.ref.WeakReference
import java.util.concurrent.Executors

object ThumbnailLoader {

    private val executor =
        Executors.newFixedThreadPool(2)

    private val cache =
        object : LruCache<String, Bitmap>(24 * 1024 * 1024) {

            override fun sizeOf(
                key: String,
                bitmap: Bitmap
            ): Int {
                return bitmap.byteCount
            }
        }

    // Views waiting for a thumbnail that is already being created,
    // so the same video is not decoded once per visible row.
    private val inFlight =
        mutableMapOf<String, MutableList<WeakReference<ImageView>>>()

    private const val MAX_THUMBNAIL_WIDTH = 512

    fun load(
        context: Context,
        uri: Uri,
        imageView: ImageView
    ) {
        val key = uri.toString()

        // Tag first, also on a cache hit: otherwise a slower async
        // load for the previous video could overwrite this image.
        imageView.tag = key

        val cached = cache.get(key)

        if (cached != null) {
            imageView.setImageBitmap(cached)
            return
        }

        // Never capture an Activity in the background task.
        val appContext = context.applicationContext

        synchronized(inFlight) {
            val waiters = inFlight[key]
            if (waiters != null) {
                waiters.add(WeakReference(imageView))
                return
            }
            inFlight[key] =
                mutableListOf(WeakReference(imageView))
        }

        executor.execute {

            val bitmap =
                createThumbnail(
                    appContext,
                    uri
                )

            if (bitmap != null) {
                cache.put(
                    key,
                    bitmap
                )
            }

            val waiters = synchronized(inFlight) {
                inFlight.remove(key).orEmpty()
            }

            waiters.forEach { reference ->

                val target = reference.get()
                    ?: return@forEach

                target.post {

                    if (target.tag == key && bitmap != null) {
                        target.setImageBitmap(bitmap)
                    }
                }
            }
        }
    }

    private fun createThumbnail(
        context: Context,
        uri: Uri
    ): Bitmap? {

        val retriever =
            MediaMetadataRetriever()

        return try {

            retriever.setDataSource(
                context,
                uri
            )

            // Videos shorter than a second have no frame at 1s.
            val frame =
                retriever.getFrameAtTime(
                    1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: retriever.getFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )

            val rotation = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
            )?.toIntOrNull() ?: 0

            frame?.let { scaleDown(applyRotation(it, rotation)) }

        } catch (_: Exception) {

            null

        } finally {

            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * A full-resolution frame (e.g. 4K) is larger than the whole
     * cache and can OOM when many rows load at once; thumbnails
     * never need more than a few hundred pixels.
     */
    private fun applyRotation(bitmap: Bitmap, rotation: Int): Bitmap {

        if (rotation % 360 == 0) {
            return bitmap
        }

        // Portrait phone videos store a landscape frame plus a
        // rotation flag; without this thumbnails lay on their side.
        val matrix = android.graphics.Matrix().apply {
            postRotate(rotation.toFloat())
        }

        val rotated = Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true
        )

        if (rotated !== bitmap) {
            bitmap.recycle()
        }

        return rotated
    }

    private fun scaleDown(bitmap: Bitmap): Bitmap {

        // Cap both dimensions: a narrow but very tall frame
        // (e.g. 480x4000) slipped past a width-only check.
        val longest = maxOf(bitmap.width, bitmap.height)

        if (longest <= MAX_THUMBNAIL_WIDTH) {
            return bitmap
        }

        val width = (bitmap.width.toLong() * MAX_THUMBNAIL_WIDTH /
            longest).toInt().coerceAtLeast(1)
        val height = (bitmap.height.toLong() * MAX_THUMBNAIL_WIDTH /
            longest).toInt().coerceAtLeast(1)

        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            width,
            height,
            true
        )

        if (scaled !== bitmap) {
            bitmap.recycle()
        }

        return scaled
    }

    fun clear() {
        cache.evictAll()
    }
}

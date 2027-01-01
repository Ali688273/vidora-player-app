package com.vidora.player

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.View

import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player

private const val VIDEO_FOLDER_EXTRA =
    "com.vidora.player.EXTRA_VIDEO_FOLDER"

internal fun PlayerActivity.handlePlaybackEnded() {

    if (isExternalVideo()) {
        return
    }

    if (repeatEnabled) {
        return
    }

    // خاموش بودن پخش خودکار یعنی توقف؛ تصادفی بودن به‌تنهایی آن را
    // لغو نمی‌کند. فقط «تکرار همه» صریح کاربر ادامه می‌دهد.
    if (
        !PlaybackSettings.autoPlayNext(this) &&
        repeatModeState != 2
    ) {

        updatePauseButton()
        updateCenterPlayButton()
        showPlayerControlsTemporarily()

        return
    }

    val currentUri =
        getIncomingVideoUri()

    if (currentUri != null) {

        val queue =
            PlaybackQueueManager.getQueue(
                this
            )

        val currentQueueIndex =
            queue.indexOfFirst {
                it.toString() ==
                    currentUri.toString()
            }

        if (currentQueueIndex >= 0) {

            PlaybackQueueManager.setCurrentIndex(
                this,
                currentQueueIndex
            )

            val nextUri =
                if (shuffleEnabled && queue.size > 1) {
                    queue.filter {
                        it.toString() != currentUri.toString()
                    }.randomOrNull()
                } else {
                    PlaybackQueueManager.getNext(
                        this,
                        repeatModeState == 2
                    )
                }

            if (nextUri != null) {

                PlaybackQueueManager.setCurrentVideo(
                    this,
                    nextUri
                )

                openVideo(nextUri)

                showTemporaryMessage(
                    p(
                        "ویدئوی بعدی صف",
                        "Next video in queue"
                    )
                )

                return
            }
        }
    }

    /*
     * اگر صف پلی‌لیست به پایان رسیده باشد،
     * دیگر نباید وارد کل MediaStore شود.
     *
     * فقط ویدئوهای همان پوشه بررسی می‌شوند.
     */
    val folder =
        getIncomingVideoFolder()

    val videos =
        if (folder.isNullOrBlank()) {
            emptyList()
        } else {
            getFolderVideoUris(
                folder
            )
        }

    if (videos.isEmpty()) {

        updatePauseButton()
        updateCenterPlayButton()
        showPlayerControlsTemporarily()

        return
    }

    val currentIndex =
        currentUri?.let { uri ->
            videos.indexOfFirst {
                it.toString() ==
                    uri.toString()
            }
        } ?: -1

    if (shuffleEnabled && videos.size > 1) {

        val candidates =
            videos.filter {
                it.toString() != currentUri?.toString()
            }

        if (candidates.isNotEmpty()) {
            openVideo(candidates.random())
            showTemporaryMessage(
                p(
                    "🔀 ویدئوی تصادفی بعدی",
                    "🔀 Random next video"
                )
            )
            return
        }
    }

    /*
     * آخرین ویدئوی پوشه:
     * پخش خودکار متوقف می‌شود و به پوشه دیگری نمی‌رود،
     * مگر تکرار همه روشن باشد که از اول پوشه شروع می‌شود.
     */
    if (
        currentIndex >= videos.lastIndex &&
        repeatModeState == 2 &&
        videos.isNotEmpty()
    ) {

        openVideo(
            videos.first()
        )

        showTemporaryMessage(
            p(
                "🔁 تکرار همه: از اول پوشه",
                "🔁 Repeat all: back to folder start"
            )
        )

        return
    }

    if (
        currentIndex < 0 ||
        currentIndex >= videos.lastIndex
    ) {

        updatePauseButton()
        updateCenterPlayButton()
        showPlayerControlsTemporarily()

        showTemporaryMessage(
            p(
                "پخش این پوشه به پایان رسید.",
                "This folder's playback has ended."
            )
        )

        return
    }

    val nextIndex =
        currentIndex + 1

    openVideo(
        videos[nextIndex]
    )

    showTemporaryMessage(
        p(
            "ویدئوی بعدی",
            "Next video"
        )
    )
}

internal fun PlayerActivity.getIncomingVideoUri(): Uri? {

    if (
        intent.action ==
        Intent.ACTION_VIEW
    ) {
        return intent.data
    }

    val uriString =
        intent.getStringExtra(
            PlayerActivity.EXTRA_VIDEO_URI
        )

    if (uriString.isNullOrBlank()) {
        return null
    }

    return Uri.parse(uriString)
}

internal fun PlayerActivity.getIncomingVideoFolder(): String? {

    val folder =
        intent.getStringExtra(
            VIDEO_FOLDER_EXTRA
        )

    return folder
        ?.trim()
        ?.takeIf {
            it.isNotEmpty()
        }
}

internal fun PlayerActivity.isExternalVideo(): Boolean {
    return intent.action ==
        Intent.ACTION_VIEW
}

internal fun PlayerActivity.initializePlayer() {

    val uri =
        getIncomingVideoUri()
            ?: run {
                showTemporaryMessage(
                    p("ویدئویی برای پخش پیدا نشد.", "No video to play.")
                )
                return
            }

    if (isExternalVideo()) {

        deleteButton.visibility =
            View.GONE

        createPlayer(
            MediaItem.fromUri(uri)
        )

        return
    }

    syncQueueCurrentVideo(uri)

    val savedSubtitle =
        SubtitleFileManager.getSubtitleUri(
            this,
            uri
        )

    if (savedSubtitle != null) {

        createPlayerWithSubtitle(
            uri,
            savedSubtitle
        )

    } else {

        createPlayer(
            MediaItem.fromUri(uri)
        )
    }
}

internal fun PlayerActivity.loadVideoWithSubtitle(
    subtitleUri: Uri
) {

    val videoUri =
        getIncomingVideoUri()
            ?: return

    SubtitleFileManager.setSubtitleUri(
        this,
        videoUri,
        subtitleUri
    )

    // انتخاب زیرنویس نباید ویدئو را از اول شروع یا ویدئوی متوقف را پخش کند.
    val position = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
    val wasPlaying = player?.isPlaying == true
    createPlayerWithSubtitle(
        videoUri,
        subtitleUri,
        resumePositionOverride = position,
        autoPlay = wasPlaying
    )
}

internal fun PlayerActivity.createPlayerWithSubtitle(
    videoUri: Uri,
    subtitleUri: Uri,
    resumePositionOverride: Long? = null,
    autoPlay: Boolean = true
) {

    val subtitleMimeType =
        getSubtitleMimeType(
            subtitleUri
        )

    val subtitleLanguage =
        detectSubtitleLanguage(
            subtitleUri
        )

    // Media3's SubtitleConfiguration has no time-offset API, so a
    // non-zero sync offset is applied by shifting the timestamps of
    // a cached copy of the subtitle file (SRT/VTT).
    val offsetMs =
        SubtitleSyncManager.getOffset(this, videoUri)
            .coerceIn(-60_000L, 60_000L) +
            SubtitleSettings.getDelay(this)
                .coerceIn(-60_000L, 60_000L)
    val effectiveSubtitleUri =
        if (offsetMs != 0L) {
            shiftedSubtitleUri(subtitleUri, offsetMs) ?: subtitleUri
        } else {
            subtitleUri
        }

    val subtitle =
        MediaItem.SubtitleConfiguration.Builder(
            effectiveSubtitleUri
        )
            .setMimeType(
                subtitleMimeType
            )
            .setLanguage(
                subtitleLanguage
            )
            .setSelectionFlags(
                C.SELECTION_FLAG_DEFAULT
            )
            .build()

    val mediaItem =
        MediaItem.Builder()
            .setUri(videoUri)
            .setSubtitleConfigurations(
                listOf(subtitle)
            )
            .build()

    createPlayer(
        mediaItem,
        resumePositionOverride = resumePositionOverride,
        autoPlay = autoPlay
    )
}

/**
 * Returns a cached copy of an SRT/VTT subtitle with every timestamp
 * shifted by [offsetMs] (positive = subtitle appears later), or null
 * when the file cannot be read or is not a text subtitle we can shift.
 */
private fun PlayerActivity.shiftedSubtitleUri(
    subtitleUri: Uri,
    offsetMs: Long
): Uri? = runCatching {
    val bytes = contentResolver.openInputStream(subtitleUri)?.use { it.readBytes() }
        ?: return@runCatching null
    // Persian .srt files are very often Windows-1256, not UTF-8.
    val text = try {
        String(bytes, Charsets.UTF_8).also {
            if (it.contains('\uFFFD')) throw IllegalArgumentException("not utf-8")
        }
    } catch (_: Exception) {
        String(bytes, java.nio.charset.Charset.forName("windows-1256"))
    }
    val isVtt = text.trimStart().startsWith("WEBVTT")
    // SRT: 00:01:02,500   VTT: 00:01:02.500 or 01:02.500
    val timing = Regex("""(\d{1,2}):(\d{2})(?::(\d{2}))?([,.])(\d{3})""")
    var shiftedAny = false
    val shifted = timing.replace(text) { match ->
        shiftedAny = true
        val (first, second, third, separator, millis) = match.destructured
        val totalMs = if (third.isEmpty()) {
            (first.toLong() * 60 + second.toLong()) * 1000 + millis.toLong()
        } else {
            ((first.toLong() * 60 + second.toLong()) * 60 + third.toLong()) * 1000 +
                millis.toLong()
        }
        val value = (totalMs + offsetMs).coerceAtLeast(0L)
        val hours = value / 3_600_000
        val minutes = (value % 3_600_000) / 60_000
        val seconds = (value % 60_000) / 1000
        val ms = value % 1000
        "%02d:%02d:%02d%s%03d".format(hours, minutes, seconds, separator, ms)
    }
    if (!shiftedAny) return@runCatching null
    val file = java.io.File(cacheDir, if (isVtt) "subtitle-shifted.vtt" else "subtitle-shifted.srt")
    file.writeText(shifted, Charsets.UTF_8)
    Uri.fromFile(file)
}.getOrNull()

internal fun PlayerActivity.getSubtitleMimeType(
    subtitleUri: Uri
): String {

    val detectedType =
        try {
            contentResolver.getType(
                subtitleUri
            )
        } catch (_: Exception) {
            null
        }

    if (
        detectedType ==
        MimeTypes.TEXT_VTT
    ) {
        return MimeTypes.TEXT_VTT
    }

    if (
        detectedType ==
        MimeTypes.APPLICATION_SUBRIP
    ) {
        return MimeTypes.APPLICATION_SUBRIP
    }

    val name =
        getDisplayName(
            subtitleUri
        ).lowercase()

    return when {

        name.endsWith(".vtt") ->
            MimeTypes.TEXT_VTT

        name.endsWith(".srt") ->
            MimeTypes.APPLICATION_SUBRIP

        else ->
            MimeTypes.APPLICATION_SUBRIP
    }
}

internal fun PlayerActivity.detectSubtitleLanguage(
    subtitleUri: Uri
): String {

    val name =
        getDisplayName(
            subtitleUri
        ).lowercase()

    return when {

        name.contains(".fa.") ||
            name.contains("_fa.") ||
            name.contains("-fa.") ->
            "fa"

        name.contains(".en.") ||
            name.contains("_en.") ||
            name.contains("-en.") ->
            "en"

        name.contains(".ar.") ||
            name.contains("_ar.") ||
            name.contains("-ar.") ->
            "ar"

        name.contains(".de.") ||
            name.contains("_de.") ||
            name.contains("-de.") ->
            "de"

        name.contains(".fr.") ||
            name.contains("_fr.") ||
            name.contains("-fr.") ->
            "fr"

        else ->
            "fa"
    }
}

internal fun PlayerActivity.getDisplayName(
    uri: Uri
): String {

    return try {

        contentResolver.query(
            uri,
            arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->

            if (cursor.moveToFirst()) {

                cursor.getString(0)
                    ?: uri.lastPathSegment
                    ?: "subtitle"

            } else {

                uri.lastPathSegment
                    ?: "subtitle"
            }

        } ?: (
            uri.lastPathSegment
                ?: "subtitle"
            )

    } catch (_: Exception) {

        uri.lastPathSegment
            ?: "subtitle"
    }
}

internal fun PlayerActivity.createPlayer(
    mediaItem: MediaItem,
    resumePositionOverride: Long? = null,
    autoPlay: Boolean = true
) {

    val currentPlayer =
        player ?: return

    val videoUri =
        mediaItem.localConfiguration
            ?.uri
            ?: return

    if (!isExternalVideo()) {
        syncQueueCurrentVideo(
            videoUri
        )
    }

    pendingAutoPlay = autoPlay
    pendingResumePosition =
        if (resumePositionOverride != null) {
            resumePositionOverride.coerceAtLeast(0L)
        } else if (
            isExternalVideo() ||
            !VidoraSettings.autoResume(this)
        ) {

            0L

        } else {

            PlaybackHistoryManager
                .getPosition(
                    this,
                    videoUri
                )
                .coerceAtLeast(0L)
        }

    resumePositionApplied =
        pendingResumePosition <= 0L

    currentSpeed =
        if (isExternalVideo()) {

            1.0f

        } else {

            VideoSpeedManager.getSpeed(
                this,
                videoUri
            )
        }

    currentPlayer.pause()

    currentPlayer.setMediaItem(
        mediaItem
    )

    if (currentSpeed.isNaN() || currentSpeed.isInfinite()) currentSpeed = 1.0f
    currentSpeed = currentSpeed.coerceIn(0.1f, 5.0f)
    repeatEnabled = repeatModeState == 1

    currentPlayer.repeatMode =
        if (repeatEnabled) {

            Player.REPEAT_MODE_ONE

        } else {

            Player.REPEAT_MODE_OFF
        }

    currentPlayer.playbackParameters =
        PlaybackParameters(
            currentSpeed
        )

    currentPlayer.prepare()

    updateSpeedText()

    val previousUri = getIncomingVideoUri()?.toString()
    intent.putExtra(
        PlayerActivity.EXTRA_VIDEO_URI,
        videoUri.toString()
    )
    if (intent.getStringExtra(PlayerActivity.EXTRA_VIDEO_NAME).isNullOrBlank() ||
        previousUri != videoUri.toString()
    ) {
        intent.putExtra(PlayerActivity.EXTRA_VIDEO_NAME, getVideoName(videoUri))
    }
    updatePlayerTitle()

    updateFavoriteButton()
    updatePauseButton()
    updateCenterPlayButton()
    updateProgress()

    applyAspectMode()

    showPlayerControlsTemporarily()

    if (
        pendingResumePosition <= 0L && pendingAutoPlay
    ) {
        currentPlayer.play()
    }
}

internal fun PlayerActivity.applyPendingResumePosition() {

    if (resumePositionApplied) {
        return
    }

    val currentPlayer =
        player ?: return

    val position =
        pendingResumePosition

    resumePositionApplied =
        true

    pendingResumePosition =
        0L

    if (position <= 0L) {

        if (pendingAutoPlay) currentPlayer.play()

        return
    }

    val duration =
        currentPlayer.duration

    val safePosition =
        if (
            duration > 0L &&
            duration != C.TIME_UNSET
        ) {

            position.coerceIn(
                0L,
                (
                    duration -
                        500L
                    ).coerceAtLeast(0L)
            )

        } else {

            position
        }

    try {

        currentPlayer.seekTo(
            safePosition
        )

    } catch (_: Exception) {
    }

    if (pendingAutoPlay) currentPlayer.play()

    updateProgress()
    updatePauseButton()
    updateCenterPlayButton()
}

internal fun PlayerActivity.syncQueueCurrentVideo(
    uri: Uri
) {

    if (isExternalVideo()) {
        return
    }

    val queue =
        PlaybackQueueManager.getQueue(
            this
        )

    if (queue.isEmpty()) {
        return
    }

    val index =
        queue.indexOfFirst {
            it.toString() ==
                uri.toString()
        }

    if (index >= 0) {

        PlaybackQueueManager.setCurrentIndex(
            this,
            index
        )
    }
}

internal fun PlayerActivity.isCurrentVideoInQueue(): Boolean {

    if (isExternalVideo()) {
        return false
    }

    val currentUri =
        getIncomingVideoUri()
            ?: return false

    return PlaybackQueueManager
        .getQueue(this)
        .any {
            it.toString() ==
                currentUri.toString()
        }
}

internal fun PlayerActivity.getVideoUris(): List<Uri> {

    if (
        ContextCompat.checkSelfPermission(
            this,
            requiredVideoPermission()
        ) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return emptyList()
    }

    val result =
        mutableListOf<Uri>()

    val collection =
        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.Q
        ) {

            MediaStore.Video.Media
                .getContentUri(
                    MediaStore.VOLUME_EXTERNAL
                )

        } else {

            MediaStore.Video.Media
                .EXTERNAL_CONTENT_URI
        }

    contentResolver.query(
        collection,
        arrayOf(
            MediaStore.Video.Media._ID
        ),
        null,
        null,
        "${MediaStore.Video.Media.DATE_ADDED} DESC"
    )?.use { cursor ->

        val idColumn =
            cursor.getColumnIndexOrThrow(
                MediaStore.Video.Media._ID
            )

        while (cursor.moveToNext()) {

            result.add(
                Uri.withAppendedPath(
                    collection,
                    cursor.getLong(
                        idColumn
                    ).toString()
                )
            )
        }
    }

    return result
}

internal fun PlayerActivity.getFolderVideoUris(
    folderName: String
): List<Uri> {

    if (
        ContextCompat.checkSelfPermission(
            this,
            requiredVideoPermission()
        ) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return emptyList()
    }

    val result =
        mutableListOf<Uri>()

    val collection =
        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.Q
        ) {

            MediaStore.Video.Media
                .getContentUri(
                    MediaStore.VOLUME_EXTERNAL
                )

        } else {

            MediaStore.Video.Media
                .EXTERNAL_CONTENT_URI
        }

    val projection =
        arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME
        )

    contentResolver.query(
        collection,
        projection,
        "${MediaStore.Video.Media.BUCKET_DISPLAY_NAME} = ?",
        arrayOf(folderName),
        "${MediaStore.Video.Media.DATE_ADDED} DESC"
    )?.use { cursor ->

        val idColumn =
            cursor.getColumnIndexOrThrow(
                MediaStore.Video.Media._ID
            )

        val folderColumn =
            cursor.getColumnIndex(
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME
            )

        while (cursor.moveToNext()) {

            val currentFolder =
                if (folderColumn >= 0) {
                    cursor.getString(
                        folderColumn
                    )
                } else {
                    null
                }

            if (
                currentFolder != folderName
            ) {
                continue
            }

            val uri =
                Uri.withAppendedPath(
                    collection,
                    cursor.getLong(
                        idColumn
                    ).toString()
                )

            if (
                HiddenVideoManager.isHidden(
                    this,
                    uri
                ) &&
                !VidoraSettings.showHidden(
                    this
                )
            ) {
                continue
            }

            result.add(
                uri
            )
        }
    }

    return result
}

internal fun PlayerActivity.requiredVideoPermission(): String {

    return if (
        Build.VERSION.SDK_INT >=
        Build.VERSION_CODES.TIRAMISU
    ) {

        Manifest.permission.READ_MEDIA_VIDEO

    } else {

        Manifest.permission.READ_EXTERNAL_STORAGE
    }
}

internal fun PlayerActivity.playPreviousVideo() {

    if (isExternalVideo()) {
        return
    }

    val currentUri =
        getIncomingVideoUri()

    if (
        currentUri != null &&
        isCurrentVideoInQueue()
    ) {

        val previousUri =
            PlaybackQueueManager.getPrevious(
                this,
                true
            )

        if (previousUri != null) {

            PlaybackQueueManager.setCurrentVideo(
                this,
                previousUri
            )

            openVideo(
                previousUri
            )

            showTemporaryMessage(
                p(
                    "ویدئوی قبلی صف",
                    "Previous video in queue"
                )
            )

            return
        }
    }

    val folder =
        getIncomingVideoFolder()

    val videos =
        if (folder.isNullOrBlank()) {
            emptyList()
        } else {
            getFolderVideoUris(
                folder
            )
        }

    if (videos.isEmpty()) {
        return
    }

    val currentIndex =
        currentUri?.let { uri ->
            videos.indexOfFirst {
                it.toString() ==
                    uri.toString()
            }
        } ?: -1

    if (
        currentIndex <= 0
    ) {

        showTemporaryMessage(
            p(
                "اولین ویدئوی این پوشه است.",
                "This is the first video in this folder."
            )
        )

        return
    }

    openVideo(
        videos[currentIndex - 1]
    )
}

internal fun PlayerActivity.playNextVideo() {

    if (isExternalVideo()) {
        return
    }

    if (shuffleEnabled && playRandomNext()) {
        return
    }

    val currentUri =
        getIncomingVideoUri()

    if (
        currentUri != null &&
        isCurrentVideoInQueue()
    ) {

        val nextUri =
            PlaybackQueueManager.getNext(
                this,
                true
            )

        if (nextUri != null) {

            PlaybackQueueManager.setCurrentVideo(
                this,
                nextUri
            )

            openVideo(
                nextUri
            )

            showTemporaryMessage(
                p(
                    "ویدئوی بعدی صف",
                    "Next video in queue"
                )
            )

            return
        }
    }

    val folder =
        getIncomingVideoFolder()

    val videos =
        if (folder.isNullOrBlank()) {
            emptyList()
        } else {
            getFolderVideoUris(
                folder
            )
        }

    if (videos.isEmpty()) {
        return
    }

    val currentIndex =
        currentUri?.let { uri ->
            videos.indexOfFirst {
                it.toString() ==
                    uri.toString()
            }
        } ?: -1

    if (
        currentIndex < 0 ||
        currentIndex >=
            videos.lastIndex
    ) {

        showTemporaryMessage(
            p(
                "آخرین ویدئوی این پوشه است.",
                "This is the last video in this folder."
            )
        )

        return
    }

    openVideo(
        videos[currentIndex + 1]
    )
}

internal fun PlayerActivity.openVideo(
    uri: Uri
) {

    savePosition()

    intent.action =
        Intent.ACTION_MAIN

    intent.data =
        null

    intent.putExtra(
        PlayerActivity.EXTRA_VIDEO_URI,
        uri.toString()
    )

    intent.putExtra(
        PlayerActivity.EXTRA_VIDEO_NAME,
        getVideoName(uri)
    )

    syncQueueCurrentVideo(uri)

    val savedSubtitle =
        SubtitleFileManager.getSubtitleUri(
            this,
            uri
        )

    if (savedSubtitle != null) {

        createPlayerWithSubtitle(
            uri,
            savedSubtitle
        )

    } else {

        createPlayer(
            MediaItem.fromUri(uri)
        )
    }

    showPlayerControlsTemporarily()
}

internal fun PlayerActivity.getVideoName(
    uri: Uri
): String {

    return try {
        contentResolver.query(
        uri,
        arrayOf(
            MediaStore.Video.Media.DISPLAY_NAME
        ),
        null,
        null,
        null
    )?.use { cursor ->

        if (cursor.moveToFirst()) {

            cursor.getString(0)
                ?: p(
                    "ویدئوی ناشناس",
                    "Unknown video"
                )

        } else {

            p(
                "ویدئوی ناشناس",
                "Unknown video"
            )
        }

    } ?: p(
        "ویدئوی ناشناس",
        "Unknown video"
    )
    } catch (_: Exception) {
        uri.lastPathSegment ?: p("ویدئوی ناشناس", "Unknown video")
    }
}

internal fun PlayerActivity.savePosition() {

    if (isExternalVideo()) {
        return
    }

    val uri =
        getIncomingVideoUri()
            ?: return

    val currentPlayer =
        player
            ?: return

    val position =
        currentPlayer.currentPosition

    val duration =
        currentPlayer.duration

    if (
        position <= 0L ||
        duration <= 0L ||
        duration == C.TIME_UNSET
    ) {
        return
    }

    // نزدیک پایان، دفعه بعد از اول شروع شود؛ نه اینکه هر بار
    // روی چند ثانیه آخر گیر کند و فوراً تمام شود.
    if (position >= duration - 3_000L) {
        PlaybackHistoryManager.clear(this, uri)
        return
    }

    PlaybackHistoryManager.save(
        this,
        uri,
        position.coerceIn(0L, duration),
        duration
    )
}

internal fun PlayerActivity.shareCurrentVideo() {

    val uri =
        getIncomingVideoUri()
            ?: return

    VideoShareManager.share(
        this,
        uri
    )
}

internal fun PlayerActivity.deleteCurrentVideo() {

    if (isExternalVideo()) {
        return
    }

    val uri =
        getIncomingVideoUri()
            ?: return

    AlertDialog.Builder(this)

        .setTitle(
            p(
                "حذف ویدئو",
                "Delete video"
            )
        )

        .setMessage(
            p(
                "آیا از حذف این ویدئو مطمئن هستید؟",
                "Are you sure you want to delete this video?"
            )
        )

        .setNegativeButton(
            p(
                "لغو",
                "Cancel"
            ),
            null
        )

        .setPositiveButton(
            p(
                "حذف",
                "Delete"
            )
        ) { _, _ ->

            deleteVideo(uri)
        }

        .show()
}

internal fun PlayerActivity.deleteVideo(
    uri: Uri
) {

    try {

        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.R
        ) {

            val pendingIntent =
                MediaStore.createDeleteRequest(
                    contentResolver,
                    listOf(uri)
                )

            startIntentSenderForResult(
                pendingIntent.intentSender,
                PlayerActivity.DELETE_REQUEST_CODE,
                null,
                0,
                0,
                0,
                null
            )

        } else {

            val deleted =
                contentResolver.delete(
                    uri,
                    null,
                    null
                )

            if (deleted > 0) {

                clearDeletedVideoData(
                    uri
                )

                showTemporaryMessage(
                    p(
                        "ویدئو حذف شد.",
                        "Video deleted."
                    )
                )

                exitPlayer()
            } else {
                showTemporaryMessage(
                    p("حذف ویدئو انجام نشد.", "Video deletion failed.")
                )
            }
        }

    } catch (_: Exception) {

        showTemporaryMessage(
            p(
                "حذف ویدئو انجام نشد.",
                "Video deletion failed."
            )
        )
    }
}

internal fun PlayerActivity.clearDeletedVideoData(
    uri: Uri
) {

    PlaybackHistoryManager.clear(
        this,
        uri
    )

    SubtitleFileManager.removeSubtitle(
        this,
        uri
    )

    PlaybackQueueManager.remove(
        this,
        uri
    )

    VideoSpeedManager.clear(
        this,
        uri
    )
}

internal fun PlayerActivity.handleDeleteResult(
    requestCode: Int,
    resultCode: Int
) {

    if (
        requestCode ==
        PlayerActivity.DELETE_REQUEST_CODE &&
        resultCode ==
        android.app.Activity.RESULT_OK
    ) {

        val uri =
            getIncomingVideoUri()

        if (uri != null) {

            clearDeletedVideoData(
                uri
            )
        }

        exitPlayer()
    }
}

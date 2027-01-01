package com.vidora.player

import android.app.AlertDialog
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.provider.OpenableColumns
import androidx.media3.common.C
import androidx.media3.ui.TrackSelectionDialogBuilder
import java.io.File
import kotlin.random.Random

/**
 * امکانات حرفه‌ای به سبک MX Player که در نسخه ۱.۱ نبودند یا تنظیماتشان
 * عمل نمی‌کرد: چرخش افقی/عمودی/خودکار، تکرار همه و پخش تصادفی،
 * گام فریم، اطلاعات فایل و کدک، ترک زیرنویس داخلی، ظاهر زیرنویس،
 * پخش پس‌زمینه صدا، قفل کودک و گام جلو/عقب قابل تنظیم.
 * هیچ‌کدام به امضا، ورک‌فلو یا تبلیغات دست نمی‌زنند.
 */
internal object MxPrefs {

    private const val PREFS = "vidora_mx_settings"
    private const val KEY_ORIENTATION = "orientation_mode" // 0 خودکار، 1 افقی، 2 عمودی
    private const val KEY_BACKGROUND_AUDIO = "background_audio"
    private const val KEY_CHILD_LOCK = "child_lock"
    private const val KEY_SEEK_STEP = "seek_step_seconds"
    private const val KEY_SHUFFLE = "shuffle"
    private const val KEY_REPEAT_STATE = "repeat_state" // 0 خاموش، 1 یکی، 2 همه

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun orientationMode(context: Context): Int =
        prefs(context).getInt(KEY_ORIENTATION, 0).coerceIn(0, 2)

    fun setOrientationMode(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_ORIENTATION, value.coerceIn(0, 2)).apply()
    }

    fun backgroundAudio(context: Context): Boolean {
        // یک منبع واحد با تنظیمات برنامه؛ مقدار قدیمی پخش‌کننده یک بار منتقل می‌شود.
        val old = prefs(context)
        if (old.contains(KEY_BACKGROUND_AUDIO)) {
            val value = old.getBoolean(KEY_BACKGROUND_AUDIO, false)
            PlaybackSettings.setBackgroundPlayback(context, value)
            old.edit().remove(KEY_BACKGROUND_AUDIO).apply()
            return value
        }
        return PlaybackSettings.backgroundPlayback(context)
    }

    fun setBackgroundAudio(context: Context, value: Boolean) {
        PlaybackSettings.setBackgroundPlayback(context, value)
    }

    fun childLock(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CHILD_LOCK, false)

    fun setChildLock(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_CHILD_LOCK, value).apply()
    }

    fun seekStepSeconds(context: Context): Int =
        prefs(context).getInt(KEY_SEEK_STEP, 10).coerceIn(3, 60)

    fun setSeekStepSeconds(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_SEEK_STEP, value.coerceIn(3, 60)).apply()
    }

    fun shuffle(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHUFFLE, false)

    fun setShuffle(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHUFFLE, value).apply()
    }

    fun repeatState(context: Context): Int =
        prefs(context).getInt(KEY_REPEAT_STATE, 0).coerceIn(0, 2)

    fun setRepeatState(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_REPEAT_STATE, value.coerceIn(0, 2)).apply()
    }
}

/** بارگذاری انتخاب‌های ذخیره‌شده کاربر در شروع پخش. */
internal fun PlayerActivity.loadMxSettings() {
    orientationMode = MxPrefs.orientationMode(this)
    repeatModeState = MxPrefs.repeatState(this)
    repeatEnabled = repeatModeState == 1
    shuffleEnabled = MxPrefs.shuffle(this)
    aspectIndex = PlaybackSettings.getDefaultAspect(this).coerceIn(0, 4)
    applyOrientationMode(orientationMode, announce = false)
    updateRotateButton()
    updateRepeatButton()
    aspectButton.text = if (isPersian()) aspectNamesFa[aspectIndex] else aspectNamesEn[aspectIndex]
}

/**
 * چرخش صفحه: ۰ خودکار با حسگر، ۱ افقی تمام‌صفحه، ۲ عمودی.
 * انتخاب ذخیره می‌شود و در طول پخش، قفل صفحه و برگشت از PiP حفظ می‌شود؛
 * چون Activity با configChanges کار می‌کند، پخش قطع نمی‌شود.
 */
internal fun PlayerActivity.applyOrientationMode(mode: Int, announce: Boolean = true) {
    orientationMode = mode.coerceIn(0, 2)
    MxPrefs.setOrientationMode(this, orientationMode)
    requestedOrientation = when (orientationMode) {
        1 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        2 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        else -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
    }
    updateRotateButton()
    if (announce) {
        showTemporaryMessage(
            when (orientationMode) {
                1 -> p("📺 افقی تمام‌صفحه", "📺 Landscape fullscreen")
                2 -> p("📱 عمودی", "📱 Portrait")
                else -> p("🔄 چرخش خودکار با حسگر", "🔄 Auto-rotate with sensor")
            }
        )
    }
}

/** یک لمس روی دکمه چرخش: افقی ⇄ عمودی، بر اساس جهت فعلی صفحه. */
internal fun PlayerActivity.toggleOrientation() {
    val isLandscape =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    applyOrientationMode(if (isLandscape) 2 else 1)
}

internal fun PlayerActivity.updateRotateButton() {
    try {
        rotateButton.text
    } catch (_: UninitializedPropertyAccessException) {
        return
    }
    val isLandscape =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    rotateButton.text = "⟳"
    rotateButton.contentDescription = p(
        "چرخش صفحه؛ نگه دارید برای چرخش خودکار",
        "Rotate screen; long-press for auto-rotate"
    )
}

internal fun PlayerActivity.showOrientationDialog() {
    val options = arrayOf(
        p("🔄 خودکار با حسگر", "🔄 Auto (sensor)"),
        p("📺 افقی تمام‌صفحه", "📺 Landscape fullscreen"),
        p("📱 عمودی", "📱 Portrait")
    )
    AlertDialog.Builder(this)
        .setTitle(p("جهت صفحه", "Screen orientation"))
        .setSingleChoiceItems(options, orientationMode) { dialog, which ->
            applyOrientationMode(which)
            dialog.dismiss()
            showPlayerControlsTemporarily()
        }
        .setNegativeButton(p("بستن", "Close"), null)
        .show()
}

internal fun PlayerActivity.isBackgroundAudioEnabled(): Boolean =
    MxPrefs.backgroundAudio(this)

internal fun PlayerActivity.toggleBackgroundAudio() {
    val enabled = !MxPrefs.backgroundAudio(this)
    MxPrefs.setBackgroundAudio(this, enabled)
    showTemporaryMessage(
        if (enabled) {
            p(
                "🎧 پخش پس‌زمینه صدا روشن شد؛ با دکمه خانه صدا ادامه دارد",
                "🎧 Background audio on; sound continues with Home"
            )
        } else {
            p("🎧 پخش پس‌زمینه صدا خاموش شد", "🎧 Background audio off")
        }
    )
}

internal fun PlayerActivity.isChildLockEnabled(): Boolean =
    MxPrefs.childLock(this)

internal fun PlayerActivity.toggleChildLock() {
    val enabled = !MxPrefs.childLock(this)
    MxPrefs.setChildLock(this, enabled)
    showTemporaryMessage(
        if (enabled) {
            p(
                "👶 قفل کودک روشن شد؛ بازکردن قفل با نگه‌داشتن است",
                "👶 Child lock on; unlock by long-press"
            )
        } else {
            p("👶 قفل کودک خاموش شد", "👶 Child lock off")
        }
    )
}

internal fun PlayerActivity.toggleShuffle() {
    shuffleEnabled = !shuffleEnabled
    MxPrefs.setShuffle(this, shuffleEnabled)
    showTemporaryMessage(
        if (shuffleEnabled) {
            p("🔀 پخش تصادفی روشن شد", "🔀 Shuffle on")
        } else {
            p("🔀 پخش تصادفی خاموش شد", "🔀 Shuffle off")
        }
    )
}

/** ویدئوی تصادفی بعدی از صف یا همان پوشه؛ اگر نشد false برمی‌گرداند. */
internal fun PlayerActivity.playRandomNext(): Boolean {
    val currentUri = getIncomingVideoUri() ?: return false
    val queue = PlaybackQueueManager.getQueue(this)
    val pool: List<android.net.Uri> =
        if (queue.size > 1 && queue.any { it.toString() == currentUri.toString() }) {
            queue
        } else {
            val folder = getIncomingVideoFolder()
            if (folder.isNullOrBlank()) emptyList() else getFolderVideoUris(folder)
        }
    val candidates = pool.filter { it.toString() != currentUri.toString() }
    if (candidates.isEmpty()) return false
    val next = candidates[Random.nextInt(candidates.size)]
    if (queue.any { it.toString() == next.toString() }) {
        PlaybackQueueManager.setCurrentVideo(this, next)
    }
    openVideo(next)
    showTemporaryMessage(p("🔀 ویدئوی تصادفی بعدی", "🔀 Random next video"))
    return true
}

/** گام فریم: توقف و جابه‌جایی به اندازه یک فریم (بر اساس نرخ فریم ویدئو). */
internal fun PlayerActivity.frameStep(forward: Boolean) {
    val currentPlayer = player ?: return
    var frameMs = 40L
    try {
        for (group in currentPlayer.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i)) continue
                val format = group.getTrackFormat(i)
                if (format.frameRate > 0f) {
                    frameMs = kotlin.math.round(1000f / format.frameRate)
                        .toLong().coerceIn(10L, 200L)
                }
            }
        }
    } catch (_: Exception) {
    }
    currentPlayer.pause()
    val duration = currentPlayer.duration
    val target = (currentPlayer.currentPosition + if (forward) frameMs else -frameMs)
        .coerceAtLeast(0L)
        .let { if (duration > 0L && duration != C.TIME_UNSET) it.coerceAtMost(duration) else it }
    currentPlayer.seekTo(target)
    updatePauseButton()
    updateCenterPlayButton()
    updateProgress()
    showTemporaryMessage(
        if (forward) p("⏭ یک فریم جلو", "⏭ One frame forward")
        else p("⏮ یک فریم عقب", "⏮ One frame back")
    )
}

internal fun PlayerActivity.showFrameStepDialog() {
    val options = arrayOf(
        p("⏭ یک فریم جلو", "⏭ One frame forward"),
        p("⏮ یک فریم عقب", "⏮ One frame back")
    )
    AlertDialog.Builder(this)
        .setTitle(p("گام فریم (پخش متوقف می‌شود)", "Frame step (pauses playback)"))
        .setItems(options) { _, which -> frameStep(which == 0) }
        .setNegativeButton(p("بستن", "Close"), null)
        .show()
}

internal fun PlayerActivity.showSeekStepDialog() {
    val steps = intArrayOf(5, 10, 15, 30)
    val options = steps.map {
        if (isPersian()) "$it ثانیه" else "$it seconds"
    }.toTypedArray()
    // اگر مقدار ذخیره‌شده جزو گزینه‌ها نیست، گزینه اشتباه تیک نخورد.
    val checked = steps.indexOf(MxPrefs.seekStepSeconds(this))
    AlertDialog.Builder(this)
        .setTitle(p("گام جلو/عقب با دو لمس", "Double-tap seek step"))
        .setSingleChoiceItems(options, checked) { dialog, which ->
            MxPrefs.setSeekStepSeconds(this, steps[which])
            dialog.dismiss()
            showTemporaryMessage(
                p("⏩ گام جلو/عقب: ${steps[which]} ثانیه", "⏩ Seek step: ${steps[which]}s")
            )
        }
        .setNegativeButton(p("بستن", "Close"), null)
        .show()
}

/** انتخاب ترک زیرنویس داخلی فایل (جدا از فایل زیرنویس خارجی). */
internal fun PlayerActivity.showSubtitleTrackDialog() {
    val currentPlayer = player ?: return
    val groups = currentPlayer.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    if (groups.isEmpty()) {
        showTemporaryMessage(
            p(
                "این ویدئو ترک زیرنویس داخلی ندارد؛ از دکمه زیرنویس فایل انتخاب کنید",
                "No embedded subtitle track; pick a file with the subtitle button"
            )
        )
        return
    }
    try {
        TrackSelectionDialogBuilder(
            this,
            p("ترک زیرنویس داخلی", "Embedded subtitle track"),
            currentPlayer,
            C.TRACK_TYPE_TEXT
        )
            .setAllowAdaptiveSelections(false)
            .setShowDisableOption(true)
            .build()
            .show()
    } catch (_: Exception) {
        showTemporaryMessage(
            p("انتخاب ترک زیرنویس در دسترس نیست", "Subtitle track selection unavailable")
        )
    }
}

/** ظاهر زیرنویس: اندازه، رنگ، پس‌زمینه، ضخامت و جای عمودی؛ همان لحظه اعمال می‌شود. */
internal fun PlayerActivity.showSubtitleAppearanceDialog() {
    fun refresh() {
        (playerView as? VidoraPlayerView)?.refreshSubtitleSettings()
    }
    val colors = listOf(
        p("سفید", "White") to 0xFFFFFFFF.toInt(),
        p("زرد", "Yellow") to 0xFFFFFF00.toInt(),
        p("سبز روشن", "Light green") to 0xFF7CFC00.toInt(),
        p("فیروزه‌ای", "Cyan") to 0xFF00E5FF.toInt(),
        p("صورتی", "Pink") to 0xFFFF80AB.toInt()
    )
    val options = arrayOf(
        p("➕ بزرگ‌تر کردن زیرنویس", "➕ Bigger subtitles"),
        p("➖ کوچک‌تر کردن زیرنویس", "➖ Smaller subtitles"),
        p("🎨 رنگ زیرنویس", "🎨 Subtitle color"),
        p(
            if (SubtitleSettings.useBackground(this)) "⬛ پس‌زمینه زیرنویس: روشن" else "⬛ پس‌زمینه زیرنویس: خاموش",
            if (SubtitleSettings.useBackground(this)) "⬛ Subtitle background: on" else "⬛ Subtitle background: off"
        ),
        p(
            if (SubtitleSettings.bold(this)) "🅱 زیرنویس ضخیم: روشن" else "🅱 زیرنویس ضخیم: خاموش",
            if (SubtitleSettings.bold(this)) "🅱 Bold subtitles: on" else "🅱 Bold subtitles: off"
        ),
        p("⬆ بالاتر بردن زیرنویس", "⬆ Move subtitles up"),
        p("⬇ پایین‌تر بردن زیرنویس", "⬇ Move subtitles down")
    )
    AlertDialog.Builder(this)
        .setTitle(p("ظاهر زیرنویس", "Subtitle appearance"))
        .setItems(options) { _, which ->
            when (which) {
                0 -> {
                    SubtitleSettings.setSize(this, SubtitleSettings.getSize(this) + 0.005f)
                    refresh(); showSubtitleAppearanceDialog()
                }
                1 -> {
                    SubtitleSettings.setSize(this, SubtitleSettings.getSize(this) - 0.005f)
                    refresh(); showSubtitleAppearanceDialog()
                }
                2 -> {
                    AlertDialog.Builder(this)
                        .setTitle(p("رنگ زیرنویس", "Subtitle color"))
                        .setItems(colors.map { it.first }.toTypedArray()) { _, colorWhich ->
                            SubtitleSettings.setColor(this, colors[colorWhich].second)
                            refresh()
                            showTemporaryMessage(
                                p("🎨 رنگ زیرنویس عوض شد", "🎨 Subtitle color changed")
                            )
                        }
                        .setNegativeButton(p("بستن", "Close"), null)
                        .show()
                }
                3 -> {
                    SubtitleSettings.setUseBackground(this, !SubtitleSettings.useBackground(this))
                    refresh(); showSubtitleAppearanceDialog()
                }
                4 -> {
                    SubtitleSettings.setBold(this, !SubtitleSettings.bold(this))
                    refresh(); showSubtitleAppearanceDialog()
                }
                5 -> {
                    SubtitleSettings.setPosition(this, SubtitleSettings.getPosition(this) - 5)
                    refresh(); showSubtitleAppearanceDialog()
                }
                6 -> {
                    SubtitleSettings.setPosition(this, SubtitleSettings.getPosition(this) + 5)
                    refresh(); showSubtitleAppearanceDialog()
                }
            }
        }
        .setNegativeButton(p("بستن", "Close"), null)
        .show()
}

/** اطلاعات فایل و کدک‌ها از ترک‌های واقعی پخش‌کننده. */
internal fun PlayerActivity.showFileInfoDialog() {
    val currentPlayer = player
    val uri = getIncomingVideoUri()
    val lines = mutableListOf<String>()

    val name = uri?.let { getVideoName(it) }
        ?: intent.getStringExtra(PlayerActivity.EXTRA_VIDEO_NAME)
    if (!name.isNullOrBlank()) lines.add(p("نام: ", "Name: ") + name)
    if (uri != null) {
        val scheme = uri.scheme ?: ""
        lines.add(
            p("منبع: ", "Source: ") + when (scheme) {
                "http", "https" -> p("لینک شبکه", "Network link") + " (${uri.host ?: ""})"
                "content" -> p("حافظه دستگاه", "Device storage")
                "file" -> p("فایل محلی", "Local file")
                else -> scheme
            }
        )
        val sizeBytes = queryFileSize(uri)
        if (sizeBytes > 0L) {
            lines.add(p("حجم: ", "Size: ") + formatFileSize(sizeBytes))
        }
    }

    if (currentPlayer != null) {
        val duration = currentPlayer.duration
        if (duration > 0L && duration != C.TIME_UNSET) {
            lines.add(p("مدت: ", "Duration: ") + formatTime(duration))
        }
        val videoSize = currentPlayer.videoSize
        if (videoSize.width > 0 && videoSize.height > 0) {
            lines.add(
                p("وضوح تصویر: ", "Resolution: ") +
                    "${videoSize.width}×${videoSize.height}"
            )
        }
        try {
            for (group in currentPlayer.currentTracks.groups) {
                for (i in 0 until group.length) {
                    if (!group.isTrackSelected(i)) continue
                    val format = group.getTrackFormat(i)
                    when (group.type) {
                        C.TRACK_TYPE_VIDEO -> {
                            val codec = format.codecs ?: format.sampleMimeType ?: "-"
                            val fps = if (format.frameRate > 0f) {
                                " • ${"%.0f".format(format.frameRate)} fps"
                            } else ""
                            val bitrate = if (format.bitrate > 0) {
                                " • ${format.bitrate / 1000} kbps"
                            } else ""
                            lines.add(p("کدک ویدئو: ", "Video codec: ") + codec + fps + bitrate)
                        }
                        C.TRACK_TYPE_AUDIO -> {
                            val codec = format.codecs ?: format.sampleMimeType ?: "-"
                            val channels = if (format.channelCount > 0) {
                                " • ${format.channelCount} " + p("کانال", "ch")
                            } else ""
                            val rate = if (format.sampleRate > 0) {
                                " • ${format.sampleRate} Hz"
                            } else ""
                            val lang = format.language?.let { " • $it" } ?: ""
                            lines.add(p("کدک صدا: ", "Audio codec: ") + codec + channels + rate + lang)
                        }
                        C.TRACK_TYPE_TEXT -> {
                            val lang = format.language ?: format.label ?: "-"
                            lines.add(p("زیرنویس داخلی: ", "Embedded subtitle: ") + lang)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        lines.add(
            p("سرعت پخش: ", "Speed: ") +
                "${"%.1f".format(currentPlayer.playbackParameters.speed)}×"
        )
    }

    if (lines.isEmpty()) {
        lines.add(p("اطلاعاتی در دسترس نیست.", "No information available."))
    }

    AlertDialog.Builder(this)
        .setTitle(p("ℹ️ اطلاعات فایل", "ℹ️ File information"))
        .setMessage(lines.joinToString("\n"))
        .setPositiveButton(p("باشه", "OK"), null)
        .show()
}

private fun PlayerActivity.queryFileSize(uri: android.net.Uri): Long {
    return try {
        when (uri.scheme) {
            "file" -> uri.path?.let { File(it).length() } ?: -1L
            "content" -> {
                var size = -1L
                contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.SIZE),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (index >= 0 && !cursor.isNull(index)) size = cursor.getLong(index)
                    }
                }
                size
            }
            else -> -1L
        }
    } catch (_: Exception) {
        -1L
    }
}

private fun formatFileSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        "${"%.2f".format(mb / 1024.0)} GB"
    } else if (mb >= 1.0) {
        "${"%.1f".format(mb)} MB"
    } else {
        "${bytes / 1024} KB"
    }
}

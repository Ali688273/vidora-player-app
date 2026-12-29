package com.vidora.player

import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import java.io.OutputStream

/** Free professional player features: equalizer/boost, screenshot, A-B, bookmarks, zoom, dual subtitle. */
object VidoraProFeatures {
    private var equalizer: Equalizer? = null
    private var loudness: LoudnessEnhancer? = null
    var abStart: Long = -1L
    var abEnd: Long = -1L
    private val handler = Handler(Looper.getMainLooper())
    private var abRunnable: Runnable? = null
    private var dualCues: List<Triple<Long, Long, String>> = emptyList()
    private var dualView: TextView? = null
    private var dualRunnable: Runnable? = null

    fun showEqualizer(activity: PlayerActivity) {
        // Session 0 = global output mix; works with the MediaController player.
        val session = 0
        runCatching {
            if (equalizer == null) equalizer = Equalizer(0, session).apply { enabled = true }
            if (loudness == null) loudness = LoudnessEnhancer(session).apply { enabled = true }
        }.onFailure { activity.showTemporaryMessage(activity.p("اکولایزر در این دستگاه نیست.", "Equalizer unavailable.")); return }
        val eq = equalizer!!; val bands = eq.numberOfBands.toInt()
        val range = eq.bandLevelRange
        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 24)
        }
        layout.addView(TextView(activity).apply { text = activity.p("🎚 تقویت صدا", "🎚 Volume boost"); textSize = 16f })
        layout.addView(SeekBar(activity).apply {
            max = 1000
            progress = (loudness?.targetGain?.toInt() ?: 0) / 2
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, v: Int, u: Boolean) {
                    runCatching { loudness?.setTargetGain(v * 2) }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        for (band in 0 until bands) {
            val freq = eq.getCenterFreq(band.toShort()) / 1000
            layout.addView(TextView(activity).apply { text = "$freq Hz" })
            layout.addView(SeekBar(activity).apply {
                max = (range[1] - range[0]).toInt()
                progress = (eq.getBandLevel(band.toShort()) - range[0]).toInt()
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, v: Int, u: Boolean) {
                        runCatching { eq.setBandLevel(band.toShort(), (range[0] + v).toShort()) }
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            })
        }
        AlertDialog.Builder(activity)
            .setTitle(activity.p("🎚 اکولایزر و تقویت صدا", "🎚 Equalizer & boost"))
            .setView(layout)
            .setPositiveButton(activity.p("تمام", "Done"), null)
            .setNeutralButton(activity.p("پیش‌فرض", "Reset")) { _, _ ->
                for (band in 0 until bands) runCatching { eq.setBandLevel(band.toShort(), 0) }
                runCatching { loudness?.setTargetGain(0) }
            }.show()
    }

    fun takeScreenshot(activity: PlayerActivity) {
        val view = activity.playerView
        if (view.width == 0 || view.height == 0) return
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val location = IntArray(2); view.getLocationInWindow(location)
        val rect = Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PixelCopy.request(activity.window, rect, bitmap, { result ->
                if (result == PixelCopy.SUCCESS) saveBitmap(activity, bitmap)
                else drawFallback(activity, view)
            }, handler)
        } else drawFallback(activity, view)
    }

    private fun drawFallback(activity: PlayerActivity, view: View) {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap)); saveBitmap(activity, bitmap)
    }

    private fun saveBitmap(activity: PlayerActivity, bitmap: Bitmap) {
        Thread {
            var out: OutputStream? = null
            try {
                val name = "Vidora_${System.currentTimeMillis()}.jpg"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Vidora")
                }
                val uri = activity.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                out = uri?.let { activity.contentResolver.openOutputStream(it) }
                if (out != null && bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
                    handler.post { activity.showTemporaryMessage(activity.p("📸 اسکرین‌شات ذخیره شد.", "📸 Screenshot saved.")) }
                } else handler.post { activity.showTemporaryMessage(activity.p("ذخیره اسکرین‌شات نشد.", "Screenshot failed.")) }
            } catch (_: Exception) {
                handler.post { activity.showTemporaryMessage(activity.p("ذخیره اسکرین‌شات نشد.", "Screenshot failed.")) }
            } finally { runCatching { out?.close() } }
        }.start()
    }

    fun toggleAbRepeat(activity: PlayerActivity) {
        val pos = activity.player?.currentPosition ?: return
        when {
            abStart < 0 -> { abStart = pos; activity.showTemporaryMessage(activity.p("🔁 نقطه A ثبت شد؛ دوباره بزن تا B ثبت شود.", "🔁 A set; tap again for B.")) }
            abEnd < 0 -> {
                if (pos <= abStart) { activity.showTemporaryMessage(activity.p("نقطه B باید بعد از A باشد.", "B must be after A.")); return }
                abEnd = pos; startAbLoop(activity)
                activity.showTemporaryMessage(activity.p("🔁 تکرار A-B روشن شد.", "🔁 A-B repeat on."))
            }
            else -> { stopAbLoop(); activity.showTemporaryMessage(activity.p("🔁 تکرار A-B خاموش شد.", "🔁 A-B repeat off.")) }
        }
    }

    private fun startAbLoop(activity: PlayerActivity) {
        stopAbLoop(keepPoints = true)
        abRunnable = object : Runnable {
            override fun run() {
                val p = activity.player ?: return
                if (abEnd > abStart && p.currentPosition >= abEnd) p.seekTo(abStart)
                handler.postDelayed(this, 250L)
            }
        }
        handler.post(abRunnable!!)
    }

    fun stopAbLoop(keepPoints: Boolean = false) {
        abRunnable?.let { handler.removeCallbacks(it) }; abRunnable = null
        if (!keepPoints) { abStart = -1L; abEnd = -1L }
    }

    private fun bookmarkKey(uri: Uri) = "bm_" + uri.toString()
    fun addBookmark(activity: PlayerActivity) {
        val uri = activity.getIncomingVideoUri() ?: return
        val pos = activity.player?.currentPosition ?: return
        val prefs = activity.getSharedPreferences("vidora_bookmarks", Context.MODE_PRIVATE)
        val set = prefs.getStringSet(bookmarkKey(uri), emptySet())!!.toMutableSet()
        set.add(pos.toString())
        prefs.edit().putStringSet(bookmarkKey(uri), set).apply()
        activity.showTemporaryMessage(activity.p("🔖 نشانه‌گذاری شد.", "🔖 Bookmarked."))
    }

    fun showBookmarks(activity: PlayerActivity) {
        val uri = activity.getIncomingVideoUri() ?: return
        val prefs = activity.getSharedPreferences("vidora_bookmarks", Context.MODE_PRIVATE)
        val points = (prefs.getStringSet(bookmarkKey(uri), emptySet()) ?: emptySet())
            .mapNotNull { it.toLongOrNull() }.sorted()
        if (points.isEmpty()) {
            activity.showTemporaryMessage(activity.p("🔖 هنوز نشانه‌ای نیست.", "🔖 No bookmarks yet.")); return
        }
        val labels = points.map { "🔖 " + formatTime(it) }.toTypedArray()
        AlertDialog.Builder(activity)
            .setTitle(activity.p("🔖 نشانه‌ها و فصل‌ها", "🔖 Bookmarks & chapters"))
            .setItems(labels) { _, which -> activity.player?.seekTo(points[which]) }
            .setNeutralButton(activity.p("پاک کردن همه", "Clear all")) { _, _ ->
                prefs.edit().remove(bookmarkKey(uri)).apply()
            }
            .setNegativeButton(activity.p("بستن", "Close"), null).show()
    }

    fun formatTime(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
        else "%02d:%02d".format(s / 60, s % 60)
    }

    fun loadDualSubtitle(activity: PlayerActivity, uri: Uri) {
        Thread {
            val text = runCatching {
                activity.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: ""
            }.getOrDefault("")
            dualCues = parseSrt(text)
            handler.post {
                if (dualCues.isEmpty()) {
                    activity.showTemporaryMessage(activity.p("زیرنویس دوم خوانده نشد.", "Second subtitle not readable."))
                } else {
                    ensureDualView(activity); startDualLoop(activity)
                    activity.showTemporaryMessage(activity.p("💬 زیرنویس دوم روشن شد.", "💬 Dual subtitle on."))
                }
            }
        }.start()
    }

    private fun ensureDualView(activity: PlayerActivity) {
        if (dualView?.parent != null) return
        dualView = TextView(activity).apply {
            setTextColor(Color.YELLOW); textSize = 16f; gravity = android.view.Gravity.CENTER
            setShadowLayer(4f, 0f, 2f, Color.BLACK)
            setPadding(24, 8, 24, 8)
        }
        val root = activity.playerView.parent as? android.view.ViewGroup ?: return
        root.addView(dualView, android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = (activity.resources.displayMetrics.density * 110).toInt()
        })
    }

    private fun startDualLoop(activity: PlayerActivity) {
        dualRunnable?.let { handler.removeCallbacks(it) }
        dualRunnable = object : Runnable {
            override fun run() {
                val pos = activity.player?.currentPosition ?: 0L
                dualView?.text = dualCues.firstOrNull { pos in it.first..it.second }?.third ?: ""
                handler.postDelayed(this, 300L)
            }
        }
        handler.post(dualRunnable!!)
    }

    fun parseSrt(text: String): List<Triple<Long, Long, String>> {
        val result = mutableListOf<Triple<Long, Long, String>>()
        val blocks = text.replace("\r\n", "\n").split(Regex("\n\\s*\n"))
        val time = Regex("(\\d+):(\\d+):(\\d+)[,.](\\d+)\\s*-->\\s*(\\d+):(\\d+):(\\d+)[,.](\\d+)")
        for (block in blocks) {
            val m = time.find(block) ?: continue
            fun ms(g: List<String>, o: Int) =
                ((g[o].toLong() * 60 + g[o + 1].toLong()) * 60 + g[o + 2].toLong()) * 1000 + g[o + 3].padEnd(3, '0').take(3).toLong()
            val g = m.groupValues
            val caption = block.substring(m.range.last + 1).trim()
                .replace(Regex("<[^>]+>"), "").replace("\n", " ")
            if (caption.isNotBlank()) result.add(Triple(ms(g, 1), ms(g, 5), caption))
        }
        return result
    }
}

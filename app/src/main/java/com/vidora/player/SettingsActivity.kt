package com.vidora.player

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import java.util.Locale

/** تنظیمات ویدورا: کارت‌های سه‌بعدی خلوت؛ هر گزینه به رفتار واقعی برنامه وصل است. */
class SettingsActivity : ComponentActivity() {
    private lateinit var root: LinearLayout
    private lateinit var card: LinearLayout
    private val folderRequestCode = 7101

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(VidoraThemeManager.wrap(VidoraLocaleManager.apply(newBase)))
    }
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); buildUi() }
    private fun t(text: String) = VidoraTextTranslator.translate(this, text)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun prefs() = getSharedPreferences("vidora_player_preferences", MODE_PRIVATE)

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(24))
            background = getDrawable(R.drawable.bg_vidora_gradient)
            VidoraLocaleManager.applyDirection(this, this@SettingsActivity)
        }
        setContentView(ScrollView(this).apply { addView(root) })
        addTitle()
        section("🎨 ظاهر و زبان")
        switchRow("حالت تاریک", "روشن/تاریک در همه صفحه‌ها اعمال می‌شود", VidoraSettings.isDarkMode(this)) {
            VidoraSettings.setDarkMode(this, it)
        }
        switchRow("نمایش ویدئوهای مخفی", "پوشه‌ها و فایل‌های مخفی در فهرست دیده شوند", VidoraSettings.showHidden(this)) {
            VidoraSettings.setShowHidden(this, it)
        }
        buttonRow("🌐 زبان برنامه", VidoraLanguageManager.languageName(this)) { showLanguageDialog(it as Button) }

        section("▶ پخش")
        switchRow("ادامه پخش از آخرین موقعیت", "ویدئو از همان دقیقه ادامه پیدا کند", VidoraSettings.autoResume(this)) {
            VidoraSettings.setAutoResume(this, it); PlaybackSettings.setResumePlayback(this, it)
        }
        switchRow("پخش خودکار ویدئوی بعدی", "بعد از پایان، ویدئوی بعدی شروع شود", PlaybackSettings.autoPlayNext(this)) {
            PlaybackSettings.setAutoPlayNext(this, it)
        }
        switchRow("پخش پس‌زمینه صدا", "با دکمه خانه صدا ادامه پیدا کند", PlaybackSettings.backgroundPlayback(this)) {
            PlaybackSettings.setBackgroundPlayback(this, it)
        }
        switchRow("روشن ماندن صفحه هنگام پخش", "صفحه وسط فیلم خاموش نشود", PlaybackSettings.keepScreenOn(this)) {
            PlaybackSettings.setKeepScreenOn(this, it)
        }
        switchRow("کنترل‌های حرکتی", "کشیدن برای صدا، نور و جلو/عقب", PlaybackSettings.gestureControls(this)) {
            PlaybackSettings.setGestureControls(this, it)
        }
        switchRow("پخش تصادفی", "ویدئوی بعدی شانسی انتخاب شود", MxPrefs.shuffle(this)) { MxPrefs.setShuffle(this, it) }
        switchRow("قفل کودک", "بازکردن قفل فقط با نگه‌داشتن", MxPrefs.childLock(this)) { MxPrefs.setChildLock(this, it) }
        seekRow("سرعت پیش‌فرض", 19, ((PlaybackSettings.getDefaultSpeed(this) - 0.25f) / 0.25f).toInt().coerceIn(0, 19),
            { "%.2fx".format(Locale.US, 0.25f + it * 0.25f) }) {
            PlaybackSettings.setDefaultSpeed(this, (0.25f + it * 0.25f).coerceIn(0.25f, 5f))
        }
        choiceRow("جهت صفحه", listOf("خودکار", "افقی", "عمودی"), MxPrefs.orientationMode(this)) {
            MxPrefs.setOrientationMode(this, it)
        }
        choiceRow("نسبت تصویر", listOf("تطبیق", "کشش", "برش", "عرض کامل", "ارتفاع کامل"),
            PlaybackSettings.getDefaultAspect(this).coerceIn(0, 4)) { PlaybackSettings.setDefaultAspect(this, it) }
        choiceRow("گام جلو/عقب با دو لمس", listOf("۵ ثانیه", "۱۰ ثانیه", "۱۵ ثانیه", "۳۰ ثانیه"),
            listOf(5, 10, 15, 30).indexOf(MxPrefs.seekStepSeconds(this)).coerceAtLeast(0)) {
            MxPrefs.setSeekStepSeconds(this, listOf(5, 10, 15, 30)[it])
        }
        choiceRow("تکرار", listOf("خاموش", "همین ویدئو", "همه"), MxPrefs.repeatState(this)) { MxPrefs.setRepeatState(this, it) }

        section("💬 زیرنویس")
        seekRow("اندازه زیرنویس", 19, ((SubtitleSettings.getSize(this) - 0.025f) / 0.005f).toInt().coerceIn(0, 19),
            { "%.1f%%".format(Locale.US, (0.025f + it * 0.005f) * 100f) }) {
            val v = (0.025f + it * 0.005f).coerceIn(0.025f, 0.12f)
            SubtitleSettings.setSize(this, v); PlaybackSettings.setSubtitleSize(this, v)
            prefs().edit().putFloat("subtitle_size", v).apply()
        }
        switchRow("نادیده گرفتن اندازه داخلی زیرنویس", "اندازه انتخابی تو اعمال شود", prefs().getBoolean("subtitle_ignore_embedded", true)) {
            prefs().edit().putBoolean("subtitle_ignore_embedded", it).apply()
        }
        switchRow("پس‌زمینه زیرنویس", "متن روی پس‌زمینه تیره خواناتر شود", SubtitleSettings.useBackground(this)) {
            SubtitleSettings.setUseBackground(this, it)
        }
        switchRow("زیرنویس ضخیم", "متن زیرنویس پررنگ شود", SubtitleSettings.bold(this)) { SubtitleSettings.setBold(this, it) }
        seekRow("جای عمودی زیرنویس", 10, (SubtitleSettings.getPosition(this) / 10).coerceIn(0, 10),
            { "${it * 10}٪" }) { SubtitleSettings.setPosition(this, it * 10) }
        seekRow("تأخیر کلی زیرنویس", 40, ((SubtitleSettings.getDelay(this) + 10000) / 500).toInt().coerceIn(0, 40),
            { "${(it * 500 - 10000)} میلی‌ثانیه" }) { SubtitleSettings.setDelay(this, (it * 500 - 10000).toLong()) }
        buttonRow("🎨 رنگ زیرنویس", "سفید، زرد، سبز یا فیروزه‌ای") { showSubtitleColor() }

        section("🧰 امکانات")
        buttonRow("🌐 پخش ویدئوی آنلاین", "لینک مستقیم ویدئو را پخش کن") {
            startActivity(Intent(this, OnlineVideoActivity::class.java))
        }
        buttonRow("🔒 پوشه خصوصی", "ویدئوهای خصوصی با رمز") {
            startActivity(Intent(this, PrivateVaultActivity::class.java))
        }
        val savedFolder = prefs().getString("media_folder_uri", null)
        buttonRow("📂 انتخاب پوشه رسانه", if (savedFolder == null) "دسترسی پوشه را به برنامه بده" else "پوشه انتخاب شده است") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }, folderRequestCode)
        }
        buttonRow("📋 مدیریت پلی‌لیست‌ها", "ساختن و حذف پلی‌لیست") { showPlaylists() }
        buttonRow("⚙️ تنظیمات برنامه در سیستم", "مجوزها و اطلاعات برنامه") {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            } catch (_: Exception) { Toast.makeText(this, t("باز نشد"), Toast.LENGTH_SHORT).show() }
        }
        buttonRow("🔄 بازگردانی همه تنظیمات", "همه گزینه‌ها به حالت اول برگردند") { confirmReset() }
    }

    private fun addTitle() {
        val title = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = getDrawable(R.drawable.bg_header_3d); elevation = dp(12).toFloat()
            setPadding(dp(16), dp(18), dp(16), dp(20))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) }
        }
        title.addView(TextView(this).apply {
            text = "⚙ تنظیمات ویدورا"; textSize = 24f; gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt()); typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        title.addView(TextView(this).apply {
            text = t("همه گزینه‌ها واقعی و ذخیره می‌شوند"); textSize = 13f; gravity = Gravity.CENTER
            setTextColor(0xFFE3E9FF.toInt()); setPadding(0, dp(4), 0, 0)
        })
        root.addView(title)
    }
    private fun section(title: String) {
        card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = getDrawable(R.drawable.bg_card_3d); elevation = dp(10).toFloat()
            setPadding(dp(16), dp(14), dp(16), dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) }
        }
        card.addView(TextView(this).apply {
            text = t(title); textSize = 18f; typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.vidora_text)); setPadding(0, 0, 0, dp(8))
        })
        root.addView(card)
    }
    private fun rowTexts(title: String, desc: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        addView(TextView(this@SettingsActivity).apply {
            text = t(title); textSize = 16f; setTextColor(getColor(R.color.vidora_text))
        })
        if (desc.isNotBlank()) addView(TextView(this@SettingsActivity).apply {
            text = t(desc); textSize = 12f; setTextColor(getColor(R.color.vidora_text_secondary))
            setPadding(0, dp(2), 0, 0)
        })
    }
    private fun switchRow(title: String, desc: String, checked: Boolean, listener: (Boolean) -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        row.addView(rowTexts(title, desc))
        row.addView(Switch(this).apply {
            isChecked = checked; contentDescription = t(title)
            setOnCheckedChangeListener { _, v -> listener(v) }
        })
        card.addView(row)
    }
    private fun buttonRow(title: String, desc: String, action: (View) -> Unit) {
        val button = Button(this).apply {
            text = "${t(title)}\n${t(desc)}"; textSize = 14f; isAllCaps = false
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            background = getDrawable(R.drawable.bg_chip_3d); elevation = dp(5).toFloat()
            setTextColor(getColor(R.color.vidora_text))
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6); bottomMargin = dp(6) }
            setOnClickListener { action(it) }
        }
        card.addView(button)
    }
    private fun seekRow(title: String, max: Int, progress: Int, label: (Int) -> String, listener: (Int) -> Unit) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        val value = TextView(this).apply {
            text = "${t(title)}: ${label(progress)}"; textSize = 16f; setTextColor(getColor(R.color.vidora_text))
        }
        box.addView(value)
        box.addView(SeekBar(this).apply {
            this.max = max; this.progress = progress; contentDescription = t(title)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    value.text = "${t(title)}: ${label(p)}"; listener(p)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        })
        card.addView(box)
    }
    private fun choiceRow(title: String, options: List<String>, selected: Int, listener: (Int) -> Unit) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        box.addView(TextView(this).apply {
            text = t(title); textSize = 16f; setTextColor(getColor(R.color.vidora_text)); setPadding(0, 0, 0, dp(6))
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val buttons = mutableListOf<Button>()
        fun paint(sel: Int) = buttons.forEachIndexed { i, b ->
            b.background = getDrawable(if (i == sel) R.drawable.bg_tab_selected else R.drawable.bg_tab_unselected)
            b.setTextColor(if (i == sel) 0xFFFFFFFF.toInt() else getColor(R.color.vidora_text))
        }
        options.forEachIndexed { i, opt ->
            val b = Button(this).apply {
                text = t(opt); textSize = 12f; isAllCaps = false; minWidth = 0
                layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(2); marginEnd = dp(2) }
                setOnClickListener { listener(i); paint(i) }
            }
            buttons.add(b); row.addView(b)
        }
        paint(selected.coerceIn(0, options.lastIndex)); box.addView(row); card.addView(box)
    }
    private fun showSubtitleColor() {
        val names = arrayOf(t("سفید"), t("زرد"), t("سبز"), t("فیروزه‌ای"))
        val colors = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFF00.toInt(), 0xFF00FF88.toInt(), 0xFF00E5FF.toInt())
        val selected = colors.indexOf(SubtitleSettings.getColor(this)).coerceAtLeast(0)
        AlertDialog.Builder(this).setTitle(t("رنگ زیرنویس"))
            .setSingleChoiceItems(names, selected) { d, which ->
                SubtitleSettings.setColor(this, colors[which]); d.dismiss()
            }.setNegativeButton(t("لغو"), null).show()
    }
    private fun showLanguageDialog(button: Button) {
        val languages = arrayOf(t("خودکار — زبان گوشی"), t("فارسی"), "English")
        val selected = when (VidoraLanguageManager.getSelectedLanguage(this)) {
            VidoraLanguageManager.FA -> 1; VidoraLanguageManager.EN -> 2; else -> 0
        }
        AlertDialog.Builder(this).setTitle(t("زبان برنامه"))
            .setSingleChoiceItems(languages, selected) { dialog, which ->
                when (which) {
                    0 -> VidoraLanguageManager.useAutomaticLanguage(this)
                    1 -> VidoraLanguageManager.setLanguage(this, VidoraLanguageManager.FA)
                    2 -> VidoraLanguageManager.setLanguage(this, VidoraLanguageManager.EN)
                }
                dialog.dismiss(); recreate()
            }.setNegativeButton(t("لغو"), null).show()
    }
    private fun showPlaylists() {
        val playlists = PlaylistManager.getPlaylists(this)
        val items = (playlists.map { "🗑 ${it.name} (${it.videos.size} ${t("ویدئو")})" } + t("➕ پلی‌لیست جدید")).toTypedArray()
        AlertDialog.Builder(this).setTitle(t("پلی‌لیست‌ها"))
            .setItems(items) { _, which ->
                if (which == playlists.size) {
                    val input = android.widget.EditText(this).apply { hint = t("نام پلی‌لیست") }
                    AlertDialog.Builder(this).setTitle(t("پلی‌لیست جدید")).setView(input)
                        .setPositiveButton(t("بساز")) { _, _ ->
                            val ok = PlaylistManager.create(this, input.text.toString())
                            Toast.makeText(this, t(if (ok) "ساخته شد" else "نام تکراری یا خالی است"), Toast.LENGTH_SHORT).show()
                        }.setNegativeButton(t("لغو"), null).show()
                } else {
                    val name = playlists[which].name
                    AlertDialog.Builder(this).setTitle(name)
                        .setMessage(t("این پلی‌لیست حذف شود؟"))
                        .setPositiveButton(t("حذف")) { _, _ -> PlaylistManager.delete(this, name) }
                        .setNegativeButton(t("لغو"), null).show()
                }
            }.setNegativeButton(t("بستن"), null).show()
    }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != folderRequestCode) return
        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) return
        try {
            contentResolver.takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (_: Exception) { }
        prefs().edit().putString("media_folder_uri", uri.toString()).apply()
        Toast.makeText(this, t("پوشه رسانه ذخیره شد"), Toast.LENGTH_SHORT).show()
        recreate()
    }
    private fun confirmReset() {
        AlertDialog.Builder(this).setTitle(t("بازگردانی همه تنظیمات"))
            .setMessage(t("همه تنظیمات ویدورا به حالت اول برگردد؟"))
            .setPositiveButton(t("بله")) { _, _ -> resetSettings() }
            .setNegativeButton(t("لغو"), null).show()
    }
    private fun resetSettings() {
        VidoraSettings.setShowHidden(this, false)
        VidoraSettings.setAutoResume(this, true)
        PlaybackSettings.setDefaultSpeed(this, 1f); PlaybackSettings.setDefaultAspect(this, 0)
        PlaybackSettings.setAutoPlayNext(this, true); PlaybackSettings.setResumePlayback(this, true)
        PlaybackSettings.setBackgroundPlayback(this, true); PlaybackSettings.setKeepScreenOn(this, true)
        PlaybackSettings.setGestureControls(this, true); PlaybackSettings.setSubtitleSize(this, 0.0533f)
        SubtitleSettings.setSize(this, 0.0533f); SubtitleSettings.setUseBackground(this, true)
        SubtitleSettings.setBold(this, false); SubtitleSettings.setPosition(this, 90)
        SubtitleSettings.setDelay(this, 0); SubtitleSettings.setColor(this, 0xFFFFFFFF.toInt())
        MxPrefs.setOrientationMode(this, 0); MxPrefs.setChildLock(this, false)
        MxPrefs.setSeekStepSeconds(this, 10); MxPrefs.setShuffle(this, false); MxPrefs.setRepeatState(this, 0)
        prefs().edit().putFloat("subtitle_size", 0.0533f).putBoolean("subtitle_ignore_embedded", true).apply()
        VidoraSettings.setDarkMode(this, true)
    }
}

package com.vidora.player

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build

object VidoraThemeManager {

    fun isDark(context: Context): Boolean =
        context.getSharedPreferences("vidora_settings", Context.MODE_PRIVATE)
            .getBoolean("dark_mode", true)

    /** حالت روشن/تاریک را روی همه اندرویدها اعمال می‌کند، نه فقط اندروید ۱۲ به بالا. */
    fun wrap(context: Context): Context {
        val config = Configuration(context.resources.configuration)
        val night = if (isDark(context)) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        return context.createConfigurationContext(config)
    }

    fun apply(context: Context, darkMode: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val uiModeManager = context.getSystemService(UiModeManager::class.java) ?: return
            val target =
                if (darkMode) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO
            // UiModeManager has no public getter for the application
            // night mode, so remember the last applied value ourselves.
            // Re-applying the same mode recreates activities again
            // on top of the explicit recreate() in VidoraSettings.
            val prefs = context.getSharedPreferences("vidora_settings", Context.MODE_PRIVATE)
            if (prefs.getInt("applied_night_mode", -1) != target) {
                uiModeManager.setApplicationNightMode(target)
                prefs.edit().putInt("applied_night_mode", target).apply()
            }
        }
    }
}

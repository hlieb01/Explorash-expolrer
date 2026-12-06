package com.explorash.app.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.explorash.app.R

/** Launcher aliases are mutually exclusive; the classic icon remains the fresh-install default. */
enum class AppIconChoice(val titleRes: Int) {
    CLASSIC(R.string.m3g_icon_classic),
    MODERN(R.string.m3g_icon_modern),
}

object AppIconController {
    private const val PREFS = "explorash_app_icon"
    private const val KEY_CHOICE = "choice"

    fun current(context: Context): AppIconChoice {
        val stored = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CHOICE, null)
        return AppIconChoice.entries.firstOrNull { it.name == stored } ?: AppIconChoice.CLASSIC
    }

    fun set(context: Context, choice: AppIconChoice) {
        val appContext = context.applicationContext
        val manager = appContext.packageManager
        val classic = ComponentName(appContext, "${appContext.packageName}.LauncherClassic")
        val modern = ComponentName(appContext, "${appContext.packageName}.LauncherModern")
        val chosen = if (choice == AppIconChoice.CLASSIC) classic else modern
        val disabled = if (choice == AppIconChoice.CLASSIC) modern else classic

        // Enable first so the launcher never observes a moment with no active launcher component.
        manager.setComponentEnabledSetting(
            chosen,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        manager.setComponentEnabledSetting(
            disabled,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CHOICE, choice.name).apply()
    }
}

package com.explorash.app.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.explorash.app.R

/** Five local launcher aliases; the classic icon remains the fresh-install default. */
enum class AppIconChoice(
    val titleRes: Int,
    val drawableRes: Int,
    val aliasName: String,
) {
    CLASSIC(R.string.m3g_icon_classic, R.drawable.launcher_icon_classic, "LauncherClassic"),
    AQUA(R.string.m4_icon_aqua, R.drawable.launcher_icon_aqua, "LauncherAqua"),
    PREMIUM(R.string.m4_icon_premium, R.drawable.launcher_icon_premium, "LauncherPremium"),
    OWL(R.string.m4_icon_owl, R.drawable.launcher_icon_owl, "LauncherOwl"),
    GREEN_FOLDER(R.string.m4_icon_green_folder, R.drawable.launcher_icon_green_folder, "LauncherGreenFolder"),
}

object AppIconController {
    private const val PREFS = "explorash_app_icon"
    private const val KEY_CHOICE = "choice"
    private const val LEGACY_MODERN_ALIAS = "LauncherModern"

    fun current(context: Context): AppIconChoice {
        val appContext = context.applicationContext
        val stored = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CHOICE, null)
        AppIconChoice.entries.firstOrNull { it.name == stored }?.let { return it }
        if (stored == "MODERN") {
            set(appContext, AppIconChoice.AQUA)
            return AppIconChoice.AQUA
        }
        return AppIconChoice.CLASSIC
    }

    fun set(context: Context, choice: AppIconChoice) {
        val appContext = context.applicationContext
        val manager = appContext.packageManager
        val allAliases = AppIconChoice.entries.map { it.aliasName } + LEGACY_MODERN_ALIAS
        val chosen = ComponentName(appContext, "${appContext.packageName}.${choice.aliasName}")

        // Enable first so the launcher never observes a moment with no active launcher component.
        manager.setComponentEnabledSetting(
            chosen,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        allAliases.filterNot { it == choice.aliasName }.forEach { alias ->
            manager.setComponentEnabledSetting(
                ComponentName(appContext, "${appContext.packageName}.$alias"),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CHOICE, choice.name).apply()
    }
}

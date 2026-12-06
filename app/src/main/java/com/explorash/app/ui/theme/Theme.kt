package com.explorash.app.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.explorash.app.R

private const val THEME_PREFS = "explorash_theme_preferences"
private const val THEME_KEY = "selected_theme"

enum class ExplorashThemeMode(
    val preferenceValue: String,
    val titleRes: Int,
    val descriptionRes: Int,
) {
    CLASSIC_CYAN("classic_cyan", R.string.m3g_theme_classic_title, R.string.m3g_theme_classic_description),
    AMOLED_DARK("amoled_dark", R.string.m3g_theme_amoled_title, R.string.m3g_theme_amoled_description),
    MATERIAL_YOU("material_you", R.string.m3g_theme_material_title, R.string.m3g_theme_material_description);

    companion object {
        fun fromPreference(value: String?): ExplorashThemeMode =
            entries.firstOrNull { it.preferenceValue == value } ?: CLASSIC_CYAN
    }
}

object ExplorashThemePreferences {
    fun get(context: Context): ExplorashThemeMode = ExplorashThemeMode.fromPreference(
        context.applicationContext.getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE)
            .getString(THEME_KEY, null),
    )

    fun set(context: Context, mode: ExplorashThemeMode) {
        context.applicationContext.getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE)
            .edit().putString(THEME_KEY, mode.preferenceValue).apply()
    }

    internal fun preferences(context: Context) = context.applicationContext
        .getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE)
}

private val ClassicLight = lightColorScheme(
    primary = Color(0xFF087FC4), onPrimary = Color.White,
    secondary = Color(0xFF42C8E8), onSecondary = Color(0xFF003543),
    background = Color(0xFFF5F8FB), surface = Color.White,
)
private val ClassicDark = darkColorScheme(
    primary = Color(0xFF72C8F4), onPrimary = Color(0xFF00344D),
    secondary = Color(0xFF7BDCF2), onSecondary = Color(0xFF003640),
)
private val AmoledDark = darkColorScheme(
    primary = Color(0xFF72C8F4), onPrimary = Color(0xFF00344D),
    secondary = Color(0xFF7BDCF2), onSecondary = Color(0xFF003640),
    background = Color.Black, surface = Color.Black,
    surfaceVariant = Color(0xFF15191C), surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF080B0D), surfaceContainer = Color(0xFF0D1114),
    surfaceContainerHigh = Color(0xFF15191C), surfaceContainerHighest = Color(0xFF1D2226),
)

@Composable
fun ExplorashTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(ExplorashThemePreferences.get(context)) }
    DisposableEffect(context) {
        val prefs = ExplorashThemePreferences.preferences(context)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == THEME_KEY) mode = ExplorashThemeMode.fromPreference(prefs.getString(THEME_KEY, null))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val systemDark = isSystemInDarkTheme()
    val dark = mode == ExplorashThemeMode.AMOLED_DARK || systemDark
    val colors = when (mode) {
        ExplorashThemeMode.CLASSIC_CYAN -> if (dark) ClassicDark else ClassicLight
        ExplorashThemeMode.AMOLED_DARK -> AmoledDark
        ExplorashThemeMode.MATERIAL_YOU -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else if (dark) ClassicDark else ClassicLight
    }
    MaterialTheme(colorScheme = colors, content = content)
}

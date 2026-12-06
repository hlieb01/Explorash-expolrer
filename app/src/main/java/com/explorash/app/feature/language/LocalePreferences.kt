package com.explorash.app.feature.language

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

private const val LANGUAGE_PREFERENCES = "explorash_language_preferences"
private const val LANGUAGE_KEY = "selected_language"

/** Persists the app's locale independently from Android's device-wide language setting. */
object LocalePreferences {
    fun get(context: Context): String = context.applicationContext
        .getSharedPreferences(LANGUAGE_PREFERENCES, Context.MODE_PRIVATE)
        .getString(LANGUAGE_KEY, "en")
        .orEmpty()
        .ifBlank { "en" }

    fun set(context: Context, language: String) {
        context.applicationContext
            .getSharedPreferences(LANGUAGE_PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(LANGUAGE_KEY, language)
            .apply()
    }

    fun localizedContext(base: Context, language: String): Context {
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(Locale.forLanguageTag(language.ifBlank { "en" }))
        return base.createConfigurationContext(configuration)
    }
}

/**
 * Provides a locale-specific Android context and resources to Compose. Updating [language]
 * recomposes the subtree and switches stringResource lookups without recreating the Activity.
 */
@Composable
fun ExplorashLocaleProvider(language: String, content: @Composable () -> Unit) {
    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, language) {
        LocalePreferences.localizedContext(baseContext, language)
    }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration,
        content = content,
    )
}

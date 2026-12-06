package com.explorash.app.feature.language

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import java.net.HttpURLConnection
import java.net.URL

/** A language entry supplied by the remote manifest or bundled fallback. */
data class WorkshopLanguage(
    val locale: String,
    val name: String,
    val nativeName: String? = null,
    val version: String? = null,
    val url: String? = null,
)

/** Fetches and parses the public language-pack index. */
object LangWorkshopRepository {
    const val MANIFEST_URL = "https://raw.githubusercontent.com/hlieb01/Explorash-lang-repository/main/index.yaml"

    val bundledFallback: List<WorkshopLanguage> = listOf(
        WorkshopLanguage(locale = "en", name = "English", nativeName = "English"),
        WorkshopLanguage(locale = "ru", name = "Russian", nativeName = "Русский"),
        WorkshopLanguage(locale = "uk", name = "Ukrainian", nativeName = "Українська"),
    )

    /** Network and YAML work always run away from the UI thread. */
    suspend fun fetchLanguages(): List<WorkshopLanguage> = withContext(Dispatchers.IO) {
        val connection = (URL(MANIFEST_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/yaml, text/yaml, text/plain")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("HTTP $status")
            val manifest = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseManifest(manifest).ifEmpty { throw IllegalStateException("Manifest contains no valid languages") }
        } finally {
            connection.disconnect()
        }
    }

    /** Accepts a YAML sequence, a sequence nested under a common key, or locale-keyed maps. */
    fun parseManifest(source: String): List<WorkshopLanguage> {
        val options = LoaderOptions().apply {
            isAllowDuplicateKeys = false
            maxAliasesForCollections = 30
            codePointLimit = 2_000_000
        }
        val root = Yaml(SafeConstructor(options)).load<Any?>(source) ?: return emptyList()
        val entries = extractEntries(root)
        return entries.mapNotNull { (key, value) ->
            val fields = value as? Map<*, *>
            if (fields == null) {
                val scalar = value?.toString()?.trim().orEmpty()
                val locale = scalar.takeIf { key == null }.orEmpty().ifBlank { key.orEmpty() }
                if (locale.isBlank() || scalar.isBlank() || key != null) null
                else WorkshopLanguage(locale = locale, name = scalar)
            } else {
                val locale = fields.string("locale", "code", "id")?.ifBlank { null } ?: key
                val name = fields.string("name", "title", "displayName")
                if (locale.isNullOrBlank() || name.isNullOrBlank()) null
                else WorkshopLanguage(
                    locale = locale,
                    name = name,
                    nativeName = fields.string("nativeName", "native_name"),
                    version = fields.string("version"),
                    url = fields.string("url"),
                )
            }
        }.distinctBy { it.locale.lowercase() }
    }

    private fun extractEntries(root: Any?): List<Pair<String?, Any?>> {
        if (root is List<*>) return root.map { null to it }
        val map = root as? Map<*, *> ?: return emptyList()
        val collectionKeys = listOf("languages", "locales", "packs", "items")
        for (key in collectionKeys) {
            val value = map.entries.firstOrNull { it.key?.toString()?.equals(key, ignoreCase = true) == true }?.value
            if (value is List<*>) return value.map { null to it }
            if (value is Map<*, *>) return value.entries.map { it.key?.toString() to it.value }
        }
        return map.entries.map { it.key?.toString() to it.value }
    }

    private fun Map<*, *>.string(vararg keys: String): String? {
        for (key in keys) {
            val value = entries.firstOrNull { it.key?.toString()?.equals(key, ignoreCase = true) == true }?.value
            if (value != null && value !is Map<*, *> && value !is List<*>) {
                value.toString().trim().takeIf(String::isNotEmpty)?.let { return it }
            }
        }
        return null
    }
}

package com.explorash.app.ui.settings

import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

internal data class RemoteVectorIcon(
    val id: String,
    val name: String,
    val imageUrl: String,
)

internal object VektorWorkshopRepository {
    const val INDEX_URL =
        "https://raw.githubusercontent.com/hlieb01/Explorash-desktopimg-vektor-workshop/main/index.yaml"

    private const val MAX_MANIFEST_BYTES = 512 * 1024

    fun fetch(): List<RemoteVectorIcon> {
        val connection = (URL(INDEX_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "text/yaml, text/plain, */*")
            instanceFollowRedirects = true
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("HTTP $status")
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_MANIFEST_BYTES) throw IllegalStateException("Manifest is too large")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            return parse(bytes.toString(Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }

    internal fun parse(source: String): List<RemoteVectorIcon> {
        val options = LoaderOptions().apply { maxAliasesForCollections = 20 }
        val root = Yaml(SafeConstructor(options)).load<Any?>(source)
        val records: Any? = when (root) {
            is List<*> -> root
            is Map<*, *> -> root["icons"] ?: root["items"] ?: root["vectors"] ?: root["data"]
            else -> null
        }
        if (records == null) return emptyList()
        require(records is List<*>) { "Expected an icons list" }

        val seenIds = mutableSetOf<String>()
        return records.take(100).mapNotNull { record ->
            val fields = record as? Map<*, *> ?: return@mapNotNull null
            val name = fields.firstString("name", "title", "label")?.trim()?.take(48)
                ?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
            val rawId = fields.firstString("id", "slug")?.trim()
                ?: name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-')
            val id = rawId.takeIf { it.matches(Regex("[a-zA-Z0-9._-]{1,64}")) }
                ?.lowercase(Locale.ROOT) ?: return@mapNotNull null
            val imageUrl = fields.firstString("image_url", "imageUrl", "icon_url", "iconUrl", "image", "icon")
                ?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
                ?: return@mapNotNull null
            if (!seenIds.add(id)) return@mapNotNull null
            RemoteVectorIcon(id = id, name = name, imageUrl = imageUrl)
        }
    }

    private fun Map<*, *>.firstString(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key -> this[key]?.toString()?.takeIf(String::isNotBlank) }
}

package com.explorash.app.feature.syntax

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private const val MANIFEST_URL = "https://raw.githubusercontent.com/hlieb01/explorash-syntax-hightlight-v1/main/index.yaml"
private const val MAX_MANIFEST_BYTES = 512 * 1024
private const val MAX_RULE_BYTES = 256 * 1024
private const val MAX_RULES = 300
private const val REQUEST_TIMEOUT_MS = 12_000

private val allowedTokens = setOf(
    "commentHash", "commentDoubleSlash", "commentBlock", "stringDouble", "stringSingle",
    "section", "keyValue", "keyword", "number", "boolean", "xmlTag",
)

/** A remote bundle; all paths remain relative to the trusted manifest origin. */
data class SyntaxHighlightBundle(
    val id: String,
    val title: String,
    val description: String,
    val iconUrl: String,
    val highlights: List<BundleHighlightFile>,
)

data class BundleHighlightFile(val fileType: String, val filePath: String)
data class HighlightRule(val token: String, val color: String)
data class InstalledHighlightSet(val fileType: String, val rules: List<HighlightRule>)

class SyntaxHighlightStoreRepository(context: Context) {
    private val root = File(context.applicationContext.filesDir, "syntax-highlights")

    suspend fun fetchManifest(): List<SyntaxHighlightBundle> = withContext(Dispatchers.IO) {
        withTimeout(20_000) {
            val source = readUrl(MANIFEST_URL, MAX_MANIFEST_BYTES)
            val options = LoaderOptions().apply {
                codePointLimit = MAX_MANIFEST_BYTES
                maxAliasesForCollections = 20
                nestingDepthLimit = 20
            }
            val parsed = Yaml(SafeConstructor(options)).load<Any?>(source)
            val document = parsed as? Map<*, *> ?: error("Manifest is not a YAML mapping")
            require(document["version"] == 1 || document["version"] == 1L) { "Unsupported manifest version" }
            val entries = document["bundles"] as? List<*> ?: error("Manifest has no bundles list")
            require(entries.size <= 200) { "Manifest contains too many bundles" }
            entries.map { raw ->
                val item = raw as? Map<*, *> ?: error("Invalid bundle entry")
                val id = item.requiredText("id", 100)
                require(id.matches(Regex("[A-Za-z0-9._-]+"))) { "Invalid bundle id" }
                val iconPath = safeRelativePath(item.requiredText("icon", 240))
                val iconUrl = resolveRemote(iconPath)
                val rawFiles = item["highlights"] as? List<*> ?: error("Bundle $id has no highlights list")
                require(rawFiles.isNotEmpty() && rawFiles.size <= 40) { "Invalid highlight count for $id" }
                val files = rawFiles.map { fileRaw ->
                    val file = fileRaw as? Map<*, *> ?: error("Invalid highlight file entry")
                    val type = file.requiredText("fileType", 30).removePrefix(".").lowercase(Locale.ROOT)
                    require(type.matches(Regex("[a-z0-9][a-z0-9._+-]{0,29}"))) { "Invalid file type" }
                    BundleHighlightFile(type, safeRelativePath(file.requiredText("file", 240)))
                }
                SyntaxHighlightBundle(
                    id = id,
                    title = item.requiredText("title", 160),
                    description = item.requiredText("description", 1200),
                    iconUrl = iconUrl,
                    highlights = files,
                )
            }
        }
    }

    suspend fun install(bundle: SyntaxHighlightBundle) = withContext(Dispatchers.IO) {
        withTimeout(45_000) {
            require(bundle.id.matches(Regex("[A-Za-z0-9._-]+"))) { "Invalid bundle id" }
            require(bundle.highlights.isNotEmpty() && bundle.highlights.size <= 40) { "Invalid bundle" }
            val staging = File(root, ".${bundle.id}.staging")
            staging.deleteRecursively()
            require(staging.mkdirs()) { "Cannot create private syntax store" }
            try {
                for (entry in bundle.highlights) {
                    val type = entry.fileType.removePrefix(".").lowercase(Locale.ROOT)
                    require(type.matches(Regex("[a-z0-9][a-z0-9._+-]{0,29}"))) { "Invalid file type" }
                    val path = safeRelativePath(entry.filePath)
                    val json = JSONObject(readUrl(resolveRemote(path), MAX_RULE_BYTES))
                    val jsonType = json.optString("fileType").removePrefix(".").lowercase(Locale.ROOT)
                    require(jsonType == type) { "Rule file type mismatch for $type" }
                    val jsonRules = json.optJSONArray("rules") ?: error("Rules missing for $type")
                    require(jsonRules.length() in 1..MAX_RULES) { "Invalid number of rules for $type" }
                    val rules = (0 until jsonRules.length()).map { index ->
                        val rule = jsonRules.optJSONObject(index) ?: error("Invalid rule in $type")
                        val token = rule.optString("token")
                        val color = rule.optString("color")
                        require(token in allowedTokens) { "Unsupported token: $token" }
                        require(color.matches(Regex("#[0-9a-fA-F]{6}(?:[0-9a-fA-F]{2})?"))) { "Invalid color for $token" }
                        HighlightRule(token, color.uppercase(Locale.ROOT))
                    }
                    File(staging, "$type.json").writeText(
                        JSONObject().put("fileType", type).put("rules", org.json.JSONArray().apply {
                            rules.forEach { put(JSONObject().put("token", it.token).put("color", it.color)) }
                        }).toString(), Charsets.UTF_8,
                    )
                }
                if (!root.exists()) require(root.mkdirs()) { "Cannot create private syntax store" }
                val target = File(root, bundle.id)
                target.deleteRecursively()
                require(staging.renameTo(target)) { "Could not finish installing bundle" }
            } finally {
                staging.deleteRecursively()
            }
        }
    }

    /** Returns the first installed rule set matching the filename suffix, longest suffix first. */
    suspend fun findInstalledRules(filename: String): InstalledHighlightSet? = withContext(Dispatchers.IO) {
        val name = filename.lowercase(Locale.ROOT)
        if (!root.isDirectory) return@withContext null
        root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.forEach { bundleDir ->
            bundleDir.listFiles()?.filter { it.isFile && it.extension == "json" }
                ?.sortedByDescending { it.nameWithoutExtension.length }
                ?.forEach { file ->
                    val type = file.nameWithoutExtension
                    if (name.endsWith(".$type") || name == type) {
                        runCatching { readInstalled(file, type) }.getOrNull()?.let { return@withContext it }
                    }
                }
        }
        null
    }

    suspend fun isInstalled(bundle: SyntaxHighlightBundle): Boolean = withContext(Dispatchers.IO) {
        val dir = File(root, bundle.id)
        bundle.highlights.isNotEmpty() && bundle.highlights.all { File(dir, "${it.fileType.removePrefix(".")}.json").isFile }
    }

    private fun readInstalled(file: File, type: String): InstalledHighlightSet {
        require(file.canonicalPath.startsWith(root.canonicalPath + File.separator))
        require(file.length() in 1..MAX_RULE_BYTES.toLong())
        val json = JSONObject(file.readText(Charsets.UTF_8))
        val array = json.getJSONArray("rules")
        require(array.length() in 1..MAX_RULES)
        val rules = (0 until array.length()).map { i ->
            val rule = array.getJSONObject(i)
            val token = rule.getString("token")
            val color = rule.getString("color")
            require(token in allowedTokens && color.matches(Regex("#[0-9a-fA-F]{6}(?:[0-9a-fA-F]{2})?")))
            HighlightRule(token, color)
        }
        return InstalledHighlightSet(type, rules)
    }

    private fun readUrl(url: String, cap: Int): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = REQUEST_TIMEOUT_MS
            connection.readTimeout = REQUEST_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json, application/yaml, text/plain, image/png")
            require(connection.responseCode in 200..299) { "HTTP ${connection.responseCode} fetching $url" }
            val length = connection.contentLengthLong
            require(length < 0 || length <= cap) { "Remote file exceeds size limit" }
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= cap) { "Remote file exceeds size limit" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun resolveRemote(path: String): String = "https://raw.githubusercontent.com/hlieb01/explorash-syntax-hightlight-v1/main/$path"

    private fun safeRelativePath(value: String): String {
        val path = value.replace('\\', '/')
        require(path.isNotBlank() && !path.startsWith('/') && !path.contains(':')) { "Invalid remote path" }
        val parts = path.split('/')
        require(parts.all { it.isNotBlank() && it != "." && it != ".." && it.matches(Regex("[A-Za-z0-9._-]+")) }) { "Invalid remote path" }
        return parts.joinToString("/")
    }

    private fun Map<*, *>.requiredText(key: String, max: Int): String {
        val value = this[key] as? String ?: error("Missing $key")
        require(value.isNotBlank() && value.length <= max) { "Invalid $key" }
        return value
    }
}

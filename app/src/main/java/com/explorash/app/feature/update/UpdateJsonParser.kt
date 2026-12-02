package com.explorash.app.feature.update

import org.json.JSONException
import org.json.JSONObject
import java.net.URI

/** Parses the published update.json document using Android's platform JSON implementation. */
object UpdateJsonParser {
    @Throws(JSONException::class, IllegalArgumentException::class)
    fun parse(json: String): UpdateInfo {
        val root = JSONObject(json)
        val versionCode = root.getLong("version_code")
        require(versionCode > 0L) { "version_code must be positive" }

        val versionName = root.getString("version_name").trim()
        require(versionName.isNotEmpty()) { "version_name must not be blank" }
        val apkUrl = root.getString("apk_url").trim()
        require(isHttpsUrl(apkUrl)) { "apk_url must be a valid HTTPS URL" }
        val changelog = root.getString("changelog")

        return UpdateInfo(versionCode, versionName, apkUrl, changelog)
    }

    internal fun isHttpsUrl(value: String): Boolean = try {
        val uri = URI(value)
        uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    } catch (_: Exception) {
        false
    }
}

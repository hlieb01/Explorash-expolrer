package com.explorash.app.feature.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Fetches update metadata from a configured HTTPS endpoint. */
class UpdateRepository(
    private val manifestUrl: String,
    private val connectTimeoutMillis: Int = 10_000,
    private val readTimeoutMillis: Int = 15_000,
) {
    init {
        require(UpdateJsonParser.isHttpsUrl(manifestUrl)) { "Manifest URL must be HTTPS" }
        require(connectTimeoutMillis > 0 && readTimeoutMillis > 0)
    }

    /** Safe to call from any coroutine context; all blocking network and parsing work runs on IO. */
    suspend fun fetch(): UpdateInfo = withContext(Dispatchers.IO) {
        val connection = (URL(manifestUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMillis
            readTimeout = readTimeoutMillis
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("Update endpoint returned HTTP $status")
            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            UpdateJsonParser.parse(json)
        } finally {
            connection.disconnect()
        }
    }
}

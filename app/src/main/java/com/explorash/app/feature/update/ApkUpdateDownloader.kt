package com.explorash.app.feature.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment

/** Enqueues an APK with the system DownloadManager; observe its completion in the host component. */
object ApkUpdateDownloader {
    /** Returns the DownloadManager request ID. Does not perform network I/O in this process. */
    fun enqueue(context: Context, update: UpdateInfo): Long {
        require(UpdateJsonParser.isHttpsUrl(update.apkUrl)) { "APK URL must be HTTPS" }
        val request = DownloadManager.Request(Uri.parse(update.apkUrl))
            .setTitle("Explorash ${update.versionName}")
            .setDescription("Завантаження оновлення")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                context.applicationContext,
                Environment.DIRECTORY_DOWNLOADS,
                "explorash-${update.versionCode}.apk",
            )
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: error("DownloadManager is unavailable")
        return manager.enqueue(request)
    }
}

package com.explorash.app.feature.apps

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

data class ApkMetadata(
    val label: String,
    val packageName: String,
    val versionName: String?,
    val versionCode: Long,
    val fileSizeBytes: Long,
)

object ApkInstaller {
    suspend fun inspect(context: Context, apk: File): ApkMetadata = withContext(Dispatchers.IO) {
        if (!apk.isFile || !apk.canRead() || !apk.extension.equals("apk", ignoreCase = true)) {
            throw IOException("APK-файл недоступен для чтения")
        }
        @Suppress("DEPRECATION")
        val packageInfo = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
            ?: throw IOException("PackageManager не смог прочитать APK")
        val applicationInfo = packageInfo.applicationInfo
            ?: throw IOException("В APK отсутствуют сведения о приложении")
        applicationInfo.sourceDir = apk.absolutePath
        applicationInfo.publicSourceDir = apk.absolutePath
        ApkMetadata(
            label = applicationInfo.loadLabel(context.packageManager).toString(),
            packageName = packageInfo.packageName,
            versionName = packageInfo.versionName,
            versionCode = packageInfo.longVersionCode,
            fileSizeBytes = apk.length(),
        )
    }

    fun canRequestUnknownSources(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    /** Copies to a narrowly scoped cache path, then grants the installer read-only content access. */
    suspend fun createInstallIntent(context: Context, apk: File): Intent = withContext(Dispatchers.IO) {
        if (!apk.isFile || !apk.canRead()) throw IOException("APK-файл недоступен для чтения")
        val shareDirectory = File(context.cacheDir, "apk_share")
        if (!shareDirectory.exists() && !shareDirectory.mkdirs()) {
            throw IOException("Не удалось подготовить APK к передаче системному установщику")
        }
        val safeName = apk.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "package.apk" }
        val sharedApk = File(shareDirectory, safeName)
        FileInputStream(apk).buffered().use { input ->
            FileOutputStream(sharedApk, false).buffered().use { output -> input.copyTo(output) }
        }
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, sharedApk)
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}

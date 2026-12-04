package com.explorash.app.feature.privileged

import android.content.Context

object PrivilegedAccessPreferences {
    private const val PREFS = "explorash_privileged_access"
    private const val USE_ROOT = "use_root_fallback"
    fun rootFallbackEnabled(context: Context): Boolean = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(USE_ROOT, false)
    fun setRootFallbackEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(USE_ROOT, enabled).apply()
    }
}

/** Selects Root only after explicit user opt-in; otherwise Shizuku is selected by default. */
class SelectedPrivilegedFileManager(context: Context) : PrivilegedFileManager {
    private val appContext = context.applicationContext
    private val shizuku by lazy { ShizukuPrivilegedFileManager(appContext) }
    private val root by lazy { RootPrivilegedFileManager() }
    private fun selected(): PrivilegedFileManager = when (
        PrivilegeResolver.selectedBackend(PrivilegedAccessPreferences.rootFallbackEnabled(appContext))
    ) {
        BackendKind.SHIZUKU -> shizuku
        BackendKind.ROOT -> root
    }

    override suspend fun availability() = selected().availability()
    override suspend fun list(path: String) = selected().list(path)
    override suspend fun exists(path: String) = selected().exists(path)
    override suspend fun isDirectory(path: String) = selected().isDirectory(path)
    override suspend fun isSymbolicLink(path: String) = selected().isSymbolicLink(path)
    override suspend fun read(path: String) = selected().read(path)
    override suspend fun write(path: String, bytes: ByteArray) = selected().write(path, bytes)
    override suspend fun copy(source: String, destination: String) = selected().copy(source, destination)
    override suspend fun move(source: String, destination: String) = selected().move(source, destination)
    override suspend fun delete(path: String, recursive: Boolean) = selected().delete(path, recursive)
    override suspend fun createDirectory(path: String, recursive: Boolean) = selected().createDirectory(path, recursive)
    override suspend fun createEmptyFile(path: String) = selected().createEmptyFile(path)
}

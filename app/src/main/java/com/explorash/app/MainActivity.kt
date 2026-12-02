package com.explorash.app

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.explorash.app.core.fs.FileRepository
import com.explorash.app.core.fs.StorageStatsReader
import com.explorash.app.core.fs.StorageUsage
import com.explorash.app.feature.apps.ApkInstaller
import com.explorash.app.feature.ftp.FtpServerScreen
import com.explorash.app.feature.media.AudioPlayerScreen
import com.explorash.app.feature.media.ImageViewerScreen
import com.explorash.app.feature.media.TextEditorScreen
import com.explorash.app.feature.privileged.PrivilegedAccessStatusScreen
import com.explorash.app.feature.privileged.SelectedPrivilegedFileManager
import com.explorash.app.feature.terminal.TermuxTerminalScreen
import com.explorash.app.feature.update.ApkUpdateDownloader
import com.explorash.app.feature.update.UpdateAvailableDialog
import com.explorash.app.feature.update.UpdateInfo
import com.explorash.app.feature.update.UpdateRepository
import com.explorash.app.ui.browser.FileBrowserScreen
import com.explorash.app.ui.browser.InternalViewer
import com.explorash.app.ui.dashboard.ExplorashDashboard
import com.explorash.app.ui.permissions.AllFilesAccessGate
import com.explorash.app.ui.settings.ThemeSettingsScreen
import com.explorash.app.ui.theme.ExplorashTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val PRIMARY_STORAGE = "/storage/emulated/0/"
private const val UPDATE_JSON_URL = "https://raw.githubusercontent.com/hlieb01/Explorash-expolrer/main/update.json"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ExplorashTheme {
                AllFilesAccessGate { ExplorashApp() }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExplorashApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fileRepository = remember(context) { FileRepository(SelectedPrivilegedFileManager(context)) }
    var destination by rememberSaveable { mutableStateOf("HOME") }
    var browserStartPath by rememberSaveable { mutableStateOf(PRIMARY_STORAGE) }
    var selectedFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var storageUsage by remember { mutableStateOf<StorageUsage?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var updateDialog by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateNotice by remember { mutableStateOf<String?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var downloadTarget by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) {
        storageUsage = withContext(Dispatchers.IO) { runCatching { StorageStatsReader.primarySharedStorage() }.getOrNull() }
    }

    fun checkForUpdate() {
        scope.launch {
            checkingUpdate = true
            updateNotice = null
            try {
                val update = UpdateRepository(UPDATE_JSON_URL).fetch()
                val current = context.packageManager.getPackageInfo(context.packageName, 0)
                if (update.versionCode > current.longVersionCode) updateDialog = update
                else updateNotice = "Explorash is up to date (${current.versionName ?: "current version"})."
            } catch (error: Exception) {
                updateNotice = "Update check failed: ${error.message ?: error.javaClass.simpleName}"
            } finally { checkingUpdate = false }
        }
    }

    val installSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val file = downloadedApk
        if (file != null && ApkInstaller.canRequestUnknownSources(context)) {
            scope.launch {
                try { context.startActivity(ApkInstaller.createInstallIntent(context, file)); downloadedApk = null }
                catch (error: Exception) { updateNotice = error.message ?: "Unable to open package installer" }
            }
        }
    }

    DisposableEffect(context, downloadTarget) {
        val target = downloadTarget
        if (target == null) return@DisposableEffect onDispose { }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiveContext: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != target.first) return
                val manager = receiveContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val cursor = manager.query(DownloadManager.Query().setFilterById(target.first))
                cursor.use {
                    if (it != null && it.moveToFirst() && it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) == DownloadManager.STATUS_SUCCESSFUL) {
                        val apk = File(receiveContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "explorash-${target.second}.apk")
                        if (apk.isFile) { downloadedApk = apk; updateNotice = null }
                        else updateNotice = "Download completed, but the APK file is missing."
                    } else updateNotice = "Update download failed. Please check your network and try again."
                }
                downloadTarget = null
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    BackHandler(enabled = destination in setOf("SETTINGS", "FTP", "ACCESS")) { destination = "HOME" }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(when (destination) {
                    "FILES" -> "Files"
                    "TERMINAL" -> "Termux command"
                    "SETTINGS" -> "Settings"
                    "FTP" -> "FTP sharing"
                    "ACCESS" -> "Privileged access"
                    "TEXT" -> selectedFilePath?.let { File(it).name } ?: "Text editor"
                    "IMAGE" -> selectedFilePath?.let { File(it).name } ?: "Image viewer"
                    "AUDIO" -> selectedFilePath?.let { File(it).name } ?: "Audio player"
                    else -> "Explorash"
                }) },
                actions = {
                    IconButton(onClick = { checkForUpdate() }, enabled = !checkingUpdate) {
                        Icon(Icons.Filled.SystemUpdateAlt, contentDescription = "Check for updates")
                    }
                    IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Settings and themes") }, onClick = { menuExpanded = false; destination = "SETTINGS" })
                        DropdownMenuItem(text = { Text("FTP sharing") }, onClick = { menuExpanded = false; destination = "FTP" })
                        DropdownMenuItem(text = { Text("Root / Shizuku access") }, onClick = { menuExpanded = false; destination = "ACCESS" })
                        DropdownMenuItem(text = { Text(if (checkingUpdate) "Checking…" else "Check for updates") }, enabled = !checkingUpdate, onClick = { menuExpanded = false; checkForUpdate() })
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = destination == "HOME", onClick = { destination = "HOME" }, icon = { Icon(Icons.Filled.Home, contentDescription = null) }, label = { Text("Home") })
                NavigationBarItem(selected = destination == "FILES", onClick = { browserStartPath = PRIMARY_STORAGE; destination = "FILES" }, icon = { Icon(Icons.Filled.Folder, contentDescription = null) }, label = { Text("Files") })
                NavigationBarItem(selected = destination == "TERMINAL", onClick = { destination = "TERMINAL" }, icon = { Icon(Icons.Filled.Code, contentDescription = null) }, label = { Text("Termux") })
            }
        },
    ) { contentPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(contentPadding)
        when (destination) {
            "FILES" -> FileBrowserScreen(
                initialPath = browserStartPath,
                onExit = { destination = "HOME" },
                onOpenInternalFile = { file, viewer ->
                    selectedFilePath = file.absolutePath
                    destination = when (viewer) {
                        InternalViewer.TEXT -> "TEXT"
                        InternalViewer.IMAGE -> "IMAGE"
                        InternalViewer.AUDIO -> "AUDIO"
                    }
                },
                repository = fileRepository,
                modifier = contentModifier,
            )
            "TERMINAL" -> TermuxTerminalScreen(modifier = contentModifier)
            "SETTINGS" -> ThemeSettingsScreen(modifier = contentModifier)
            "FTP" -> FtpServerScreen(onBack = { destination = "HOME" }, modifier = contentModifier)
            "ACCESS" -> PrivilegedAccessStatusScreen(modifier = contentModifier)
            "TEXT" -> selectedFilePath?.let { TextEditorScreen(File(it), fileRepository, onBack = { destination = "FILES" }) }
                ?: run { destination = "FILES"; Unit }
            "IMAGE" -> selectedFilePath?.let { ImageViewerScreen(File(it), fileRepository, onBack = { destination = "FILES" }) }
                ?: run { destination = "FILES"; Unit }
            "AUDIO" -> selectedFilePath?.let { AudioPlayerScreen(File(it), fileRepository, onBack = { destination = "FILES" }) }
                ?: run { destination = "FILES"; Unit }
            else -> ExplorashDashboard(
                storageUsage = storageUsage,
                onOpenMainStorage = { browserStartPath = PRIMARY_STORAGE; destination = "FILES" },
                onOpenDownloads = {
                    browserStartPath = File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS).absolutePath
                    destination = "FILES"
                },
                modifier = contentModifier,
            )
        }
    }

    updateDialog?.let { update ->
        UpdateAvailableDialog(update, onDismiss = { updateDialog = null }) { available ->
            try {
                val id = ApkUpdateDownloader.enqueue(context, available)
                downloadTarget = id to available.versionCode
                updateDialog = null
                updateNotice = "Downloading Explorash ${available.versionName}…"
            } catch (error: Exception) { updateNotice = error.message ?: "Could not start APK download" }
        }
    }

    downloadedApk?.let { file ->
        AlertDialog(
            onDismissRequest = { downloadedApk = null },
            title = { Text("Update ready to install") },
            text = { Text("The APK will be handed to Android's package installer. Installation requires your confirmation.") },
            confirmButton = { TextButton(onClick = {
                if (!ApkInstaller.canRequestUnknownSources(context)) installSettings.launch(ApkInstaller.unknownSourcesSettingsIntent(context))
                else scope.launch {
                    try { context.startActivity(ApkInstaller.createInstallIntent(context, file)); downloadedApk = null }
                    catch (error: Exception) { updateNotice = error.message ?: "Unable to open package installer" }
                }
            }) { Text("Install") } },
            dismissButton = { TextButton(onClick = { downloadedApk = null }) { Text("Later") } },
        )
    }

    updateNotice?.let { message ->
        AlertDialog(
            onDismissRequest = { updateNotice = null },
            title = { Text("Updater") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { updateNotice = null }) { Text("OK") } },
        )
    }
}

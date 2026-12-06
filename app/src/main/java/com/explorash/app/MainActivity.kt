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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.explorash.app.core.fs.FileRepository
import com.explorash.app.core.fs.StorageStatsReader
import com.explorash.app.core.fs.StorageUsage
import com.explorash.app.feature.archive.ArchiveRepository
import com.explorash.app.feature.archive.ArchiveViewerScreen
import com.explorash.app.feature.apps.ApkInstaller
import com.explorash.app.feature.ftp.FtpServerScreen
import com.explorash.app.feature.language.ExplorashLocaleProvider
import com.explorash.app.feature.language.LangWorkshopScreen
import com.explorash.app.feature.language.LocalePreferences
import com.explorash.app.feature.media.AudioPlayerScreen
import com.explorash.app.feature.media.ImageViewerScreen
import com.explorash.app.feature.media.TextEditorScreen
import com.explorash.app.feature.media.VideoPlayerScreen
import com.explorash.app.feature.syntax.SyntaxHighlightStoreScreen
import com.explorash.app.feature.privileged.PrivilegedAccessStatusScreen
import com.explorash.app.feature.privileged.SelectedPrivilegedFileManager
import com.explorash.app.feature.sql.SqlClientScreen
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
import com.explorash.app.ui.settings.VektorWorkshopScreen
import com.explorash.app.ui.theme.ExplorashTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

private const val PRIMARY_STORAGE = "/storage/emulated/0/"
private const val UPDATE_JSON_URL = "https://raw.githubusercontent.com/hlieb01/Explorash-expolrer/main/update.json"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var selectedLanguage by rememberSaveable {
                mutableStateOf(LocalePreferences.get(this@MainActivity))
            }
            ExplorashLocaleProvider(language = selectedLanguage) {
                ExplorashTheme {
                    AllFilesAccessGate {
                        ExplorashApp(
                            selectedLanguage = selectedLanguage,
                            onSelectLanguage = { language ->
                                LocalePreferences.set(applicationContext, language)
                                selectedLanguage = language
                            },
                        )
                    }
                }
            }
        }
    }
}

private enum class WorkspaceKind(val titleRes: Int) {
    STORAGE(R.string.m3f_workspace_storage), CONSOLE(R.string.m3f_workspace_console), FTP(R.string.m3f_workspace_ftp), SAFE(R.string.m3f_workspace_safe), VIEWER(R.string.m3f_workspace_viewer),
}

private sealed interface WorkspaceRoute {
    data class Text(val file: File) : WorkspaceRoute
    data class Image(val file: File) : WorkspaceRoute
    data class Audio(val file: File) : WorkspaceRoute
    data class Video(val file: File) : WorkspaceRoute
    data class Archive(val file: File) : WorkspaceRoute
    data class Sql(val file: File) : WorkspaceRoute
}

private class WorkspaceTab(val id: Long, val kind: WorkspaceKind, val startPath: String = PRIMARY_STORAGE) {
    var route by mutableStateOf<WorkspaceRoute?>(null)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun ExplorashApp(
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fileRepository = remember(context) { FileRepository(SelectedPrivilegedFileManager(context)) }
    val archiveRepository = remember { ArchiveRepository() }
    val workspaces = remember { mutableStateListOf(WorkspaceTab(1L, WorkspaceKind.STORAGE)) }
    val nextWorkspaceId = remember { AtomicLong(2L) }
    val pagerState = rememberPagerState(pageCount = { workspaces.size })
    var auxiliaryDestination by rememberSaveable { mutableStateOf<String?>(null) }
    var addMenuExpanded by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var storageUsage by remember { mutableStateOf<StorageUsage?>(null) }
    var updateDialog by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateNotice by remember { mutableStateOf<String?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var downloadTarget by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) {
        storageUsage = withContext(Dispatchers.IO) { runCatching { StorageStatsReader.primarySharedStorage() }.getOrNull() }
    }
    LaunchedEffect(workspaces.size) {
        if (workspaces.isNotEmpty() && pagerState.currentPage >= workspaces.size) {
            pagerState.scrollToPage(workspaces.lastIndex)
        }
    }

    fun addWorkspace(kind: WorkspaceKind, startPath: String = PRIMARY_STORAGE) {
        val tab = WorkspaceTab(nextWorkspaceId.getAndIncrement(), kind, startPath)
        workspaces.add(tab)
        auxiliaryDestination = null
        scope.launch { pagerState.animateScrollToPage(workspaces.lastIndex) }
    }

    fun openViewerTab(file: File, route: WorkspaceRoute) {
        val tab = WorkspaceTab(
            nextWorkspaceId.getAndIncrement(),
            WorkspaceKind.VIEWER,
            file.parentFile?.absolutePath ?: PRIMARY_STORAGE,
        )
        tab.route = route
        workspaces.add(tab)
        auxiliaryDestination = null
        scope.launch { pagerState.animateScrollToPage(workspaces.lastIndex) }
    }

    fun closeWorkspace(index: Int) {
        if (index !in workspaces.indices) return
        if (workspaces.size == 1) {
            workspaces[0] = WorkspaceTab(nextWorkspaceId.getAndIncrement(), WorkspaceKind.STORAGE)
            auxiliaryDestination = null
            scope.launch { pagerState.scrollToPage(0) }
            return
        }
        val current = pagerState.currentPage
        workspaces.removeAt(index)
        val target = when {
            index < current -> current - 1
            index == current -> index.coerceAtMost(workspaces.lastIndex)
            else -> current
        }.coerceIn(0, workspaces.lastIndex)
        scope.launch { pagerState.animateScrollToPage(target) }
    }

    fun checkForUpdate() {
        scope.launch {
            checkingUpdate = true
            updateNotice = null
            try {
                val update = UpdateRepository(UPDATE_JSON_URL).fetch()
                val current = context.packageManager.getPackageInfo(context.packageName, 0)
                if (update.versionCode > current.longVersionCode) updateDialog = update
                else updateNotice = context.getString(R.string.m3f_up_to_date, current.versionName ?: context.getString(R.string.m3f_current_version))
            } catch (error: Exception) {
                updateNotice = context.getString(R.string.m3f_update_check_failed, error.message ?: error.javaClass.simpleName)
            } finally { checkingUpdate = false }
        }
    }

    val installSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val file = downloadedApk
        if (file != null && ApkInstaller.canRequestUnknownSources(context)) {
            scope.launch {
                try { context.startActivity(ApkInstaller.createInstallIntent(context, file)); downloadedApk = null }
                catch (error: Exception) { updateNotice = error.message ?: context.getString(R.string.m3f_installer_open_failed) }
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
                        else updateNotice = receiveContext.getString(R.string.m3f_download_apk_missing)
                    } else updateNotice = receiveContext.getString(R.string.m3f_download_failed)
                }
                downloadTarget = null
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    BackHandler(enabled = auxiliaryDestination != null) {
        auxiliaryDestination = when (auxiliaryDestination) {
            "SYNTAX_STORE", "LANG_WORKSHOP" -> "SETTINGS"
            else -> null
        }
    }

    val selectedIndex = pagerState.currentPage.coerceIn(0, workspaces.lastIndex)
    val selectedWorkspace = workspaces[selectedIndex]
    val viewerTitle = if (auxiliaryDestination == null) selectedWorkspace.route?.let { route ->
        when (route) {
            is WorkspaceRoute.Text -> route.file.name
            is WorkspaceRoute.Image -> route.file.name
            is WorkspaceRoute.Audio -> route.file.name
            is WorkspaceRoute.Video -> route.file.name
            is WorkspaceRoute.Archive -> route.file.name
            is WorkspaceRoute.Sql -> context.getString(R.string.m3f_sql_file_title, route.file.name)
        }
    } else null

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(viewerTitle?.let { context.getString(R.string.m3f_app_title_with_page, it) } ?: context.getString(R.string.m3f_app_name), maxLines = 1) },
                    actions = {
                        IconButton(onClick = ::checkForUpdate, enabled = !checkingUpdate) {
                            Icon(Icons.Filled.SystemUpdateAlt, contentDescription = stringResource(R.string.m3f_check_updates))
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.m3f_more)) }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.m3f_dashboard)) }, onClick = { menuExpanded = false; auxiliaryDestination = "HOME" })
                                DropdownMenuItem(text = { Text(stringResource(R.string.m3f_settings_themes)) }, onClick = { menuExpanded = false; auxiliaryDestination = "SETTINGS" })
                                DropdownMenuItem(text = { Text(stringResource(R.string.m3f_root_access)) }, onClick = { menuExpanded = false; auxiliaryDestination = "ACCESS" })
                                DropdownMenuItem(text = { Text(if (checkingUpdate) stringResource(R.string.m3f_checking) else stringResource(R.string.m3f_check_updates)) }, enabled = !checkingUpdate, onClick = { menuExpanded = false; checkForUpdate() })
                            }
                        }
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScrollableTabRow(
                        selectedTabIndex = selectedIndex,
                        modifier = Modifier.weight(1f),
                        edgePadding = 4.dp,
                    ) {
                        workspaces.forEachIndexed { index, tab ->
                            val sameTypeOrdinal = workspaces.take(index + 1).count { it.kind == tab.kind }
                            val totalSameType = workspaces.count { it.kind == tab.kind }
                            val viewerName = when (val route = tab.route) {
                                is WorkspaceRoute.Text -> route.file.name
                                is WorkspaceRoute.Image -> route.file.name
                                is WorkspaceRoute.Audio -> route.file.name
                                is WorkspaceRoute.Video -> route.file.name
                                else -> null
                            }
                            val label = viewerName ?: if (totalSameType > 1) context.getString(R.string.m3f_workspace_numbered, stringResource(tab.kind.titleRes), sameTypeOrdinal) else stringResource(tab.kind.titleRes)
                            Tab(selected = index == selectedIndex, onClick = {
                                auxiliaryDestination = null
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }, text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when (tab.kind) {
                                            WorkspaceKind.STORAGE, WorkspaceKind.SAFE, WorkspaceKind.FTP -> Icons.Filled.Folder
                                            WorkspaceKind.CONSOLE -> Icons.Filled.Code
                                            WorkspaceKind.VIEWER -> Icons.Filled.InsertDriveFile
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(label, modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                                    if (workspaces.size > 1) {
                                        IconButton(onClick = { closeWorkspace(index) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.m3f_close_tab, label), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            })
                        }
                    }
                    Box {
                        IconButton(onClick = { addMenuExpanded = true }) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.m3f_new_workspace)) }
                        DropdownMenu(expanded = addMenuExpanded, onDismissRequest = { addMenuExpanded = false }) {
                            WorkspaceKind.entries.filter { it != WorkspaceKind.VIEWER }.forEach { kind ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(kind.titleRes)) },
                                    leadingIcon = { Icon(if (kind == WorkspaceKind.CONSOLE) Icons.Filled.Code else if (kind == WorkspaceKind.SAFE) Icons.Filled.Lock else Icons.Filled.Folder, contentDescription = null) },
                                    onClick = { addMenuExpanded = false; addWorkspace(kind) },
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { contentPadding ->
        Box(Modifier.fillMaxSize().padding(contentPadding)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = auxiliaryDestination == null,
                key = { page -> workspaces[page].id },
            ) { page ->
                val tab = workspaces.getOrNull(page) ?: return@HorizontalPager
                key(tab.id) {
                    WorkspacePage(
                        tab = tab,
                        fileRepository = fileRepository,
                        archiveRepository = archiveRepository,
                        active = pagerState.currentPage == page && auxiliaryDestination == null,
                        onOpenViewer = ::openViewerTab,
                        onCloseViewer = { closeWorkspace(page) },
                        onExitAtRoot = { auxiliaryDestination = "HOME" },
                    )
                }
            }
            when (auxiliaryDestination) {
                "HOME" -> ExplorashDashboard(
                    storageUsage = storageUsage,
                    onOpenMainStorage = { addWorkspace(WorkspaceKind.STORAGE, PRIMARY_STORAGE) },
                    onOpenDownloads = { addWorkspace(WorkspaceKind.STORAGE, File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS).absolutePath) },
                    modifier = Modifier.fillMaxSize(),
                )
                "SETTINGS" -> ThemeSettingsScreen(
                    modifier = Modifier.fillMaxSize(),
                    onOpenSyntaxStore = { auxiliaryDestination = "SYNTAX_STORE" },
                    onOpenLangWorkshop = { auxiliaryDestination = "LANG_WORKSHOP" },
                    onOpenVektorWorkshop = { auxiliaryDestination = "VEKTOR_WORKSHOP" },
                    selectedLanguage = selectedLanguage,
                )
                "LANG_WORKSHOP" -> LangWorkshopScreen(
                    modifier = Modifier.fillMaxSize(),
                    selectedLanguage = selectedLanguage,
                    onSelectLanguage = onSelectLanguage,
                )
                "SYNTAX_STORE" -> SyntaxHighlightStoreScreen(modifier = Modifier.fillMaxSize())
                "VEKTOR_WORKSHOP" -> VektorWorkshopScreen(
                    modifier = Modifier.fillMaxSize(),
                    onBack = { auxiliaryDestination = "SETTINGS" },
                )
                "ACCESS" -> PrivilegedAccessStatusScreen(modifier = Modifier.fillMaxSize())
            }
        }
    }

    updateDialog?.let { update ->
        UpdateAvailableDialog(update, onDismiss = { updateDialog = null }) { available ->
            try {
                val id = ApkUpdateDownloader.enqueue(context, available)
                downloadTarget = id to available.versionCode
                updateDialog = null
                updateNotice = context.getString(R.string.m3f_downloading_update, available.versionName)
            } catch (error: Exception) { updateNotice = error.message ?: context.getString(R.string.m3f_download_start_failed) }
        }
    }

    downloadedApk?.let { file ->
        AlertDialog(
            onDismissRequest = { downloadedApk = null },
            title = { Text(stringResource(R.string.m3f_update_ready)) },
            text = { Text(stringResource(R.string.m3f_install_explanation)) },
            confirmButton = { TextButton(onClick = {
                if (!ApkInstaller.canRequestUnknownSources(context)) installSettings.launch(ApkInstaller.unknownSourcesSettingsIntent(context))
                else scope.launch {
                    try { context.startActivity(ApkInstaller.createInstallIntent(context, file)); downloadedApk = null }
                    catch (error: Exception) { updateNotice = error.message ?: context.getString(R.string.m3f_installer_open_failed) }
                }
            }) { Text(stringResource(R.string.m3f_install)) } },
            dismissButton = { TextButton(onClick = { downloadedApk = null }) { Text(stringResource(R.string.m3f_later)) } },
        )
    }

    updateNotice?.let { message ->
        AlertDialog(
            onDismissRequest = { updateNotice = null },
            title = { Text(stringResource(R.string.m3f_updater)) },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { updateNotice = null }) { Text(stringResource(R.string.m3f_ok)) } },
        )
    }
}

@Composable
private fun WorkspacePage(
    tab: WorkspaceTab,
    fileRepository: FileRepository,
    archiveRepository: ArchiveRepository,
    active: Boolean,
    onOpenViewer: (File, WorkspaceRoute) -> Unit,
    onCloseViewer: () -> Unit,
    onExitAtRoot: () -> Unit,
) {
    val context = LocalContext.current
    when (val route = tab.route) {
        is WorkspaceRoute.Text -> TextEditorScreen(route.file, fileRepository, onBack = onCloseViewer)
        is WorkspaceRoute.Image -> ImageViewerScreen(route.file, fileRepository, onBack = onCloseViewer)
        is WorkspaceRoute.Audio -> AudioPlayerScreen(route.file, fileRepository, onBack = onCloseViewer)
        is WorkspaceRoute.Video -> VideoPlayerScreen(route.file, fileRepository, active = active, onBack = onCloseViewer)
        is WorkspaceRoute.Archive -> ArchiveViewerScreen(route.file, archiveRepository, onBack = { tab.route = null }, modifier = Modifier.fillMaxSize())
        is WorkspaceRoute.Sql -> SqlClientScreen(route.file, fileRepository, onBack = { tab.route = null }, modifier = Modifier.fillMaxSize())
        null -> when (tab.kind) {
            WorkspaceKind.STORAGE -> browserPage(tab, fileRepository, onExitAtRoot, onOpenViewer)
            WorkspaceKind.CONSOLE -> TermuxTerminalScreen(modifier = Modifier.fillMaxSize(), active = active)
            WorkspaceKind.FTP -> FtpServerScreen(onBack = onExitAtRoot, modifier = Modifier.fillMaxSize())
            WorkspaceKind.SAFE -> {
                val safeFolder = remember(context) { File(context.filesDir, "explorash-safe").apply { mkdirs() } }
                Column(Modifier.fillMaxSize()) {
                    Text(
                        stringResource(R.string.m3f_safe_explanation),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FileBrowserScreen(
                        initialPath = safeFolder.absolutePath,
                        onExit = onExitAtRoot,
                        onOpenInternalFile = { file, viewer -> onOpenViewer(file, routeFor(file, viewer)) },
                        onOpenAsText = { onOpenViewer(it, WorkspaceRoute.Text(it)) },
                        onOpenArchive = { tab.route = WorkspaceRoute.Archive(it) },
                        onOpenSql = { tab.route = WorkspaceRoute.Sql(it) },
                        repository = fileRepository,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            WorkspaceKind.VIEWER -> Text(stringResource(R.string.m3f_viewer_closed))
        }
    }
}

@Composable
private fun browserPage(
    tab: WorkspaceTab,
    repository: FileRepository,
    onExitAtRoot: () -> Unit,
    onOpenViewer: (File, WorkspaceRoute) -> Unit,
) {
    FileBrowserScreen(
        initialPath = tab.startPath,
        onExit = onExitAtRoot,
        onOpenInternalFile = { file, viewer -> onOpenViewer(file, routeFor(file, viewer)) },
        onOpenAsText = { onOpenViewer(it, WorkspaceRoute.Text(it)) },
        onOpenArchive = { tab.route = WorkspaceRoute.Archive(it) },
        onOpenSql = { tab.route = WorkspaceRoute.Sql(it) },
        repository = repository,
        modifier = Modifier.fillMaxSize(),
    )
}

private fun routeFor(file: File, viewer: InternalViewer): WorkspaceRoute = when (viewer) {
    InternalViewer.TEXT -> WorkspaceRoute.Text(file)
    InternalViewer.IMAGE -> WorkspaceRoute.Image(file)
    InternalViewer.AUDIO -> WorkspaceRoute.Audio(file)
    InternalViewer.VIDEO -> WorkspaceRoute.Video(file)
}

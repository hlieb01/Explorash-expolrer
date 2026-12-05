package com.explorash.app.ui.browser

import android.content.ActivityNotFoundException
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.explorash.app.core.fs.FileRepository
import com.explorash.app.feature.apps.ApkInstaller
import com.explorash.app.feature.apps.ApkMetadata
import kotlinx.coroutines.launch
import java.io.File
import java.nio.file.Files
import java.util.Locale

private const val MAIN_STORAGE_PATH = "/storage/emulated/0/"

enum class InternalViewer { TEXT, IMAGE, AUDIO, VIDEO }

private enum class FileAction { CREATE, RENAME, MOVE, COPY, DELETE }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FileBrowserScreen(
    initialPath: String = MAIN_STORAGE_PATH,
    onExit: () -> Unit,
    onOpenInternalFile: (File, InternalViewer) -> Unit,
    onOpenAsText: (File) -> Unit,
    onOpenArchive: (File) -> Unit,
    onOpenSql: (File) -> Unit,
    repository: FileRepository,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentPath by rememberSaveable(initialPath) { mutableStateOf(File(initialPath).absolutePath) }
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    var apkDialog by remember { mutableStateOf<Pair<File, ApkMetadata>?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var selectedFile by remember { mutableStateOf<File?>(null) }
    var action by remember { mutableStateOf<FileAction?>(null) }
    var propertiesFile by remember { mutableStateOf<File?>(null) }
    var textInput by remember { mutableStateOf("") }
    var destinationInput by remember { mutableStateOf("") }
    var createType by remember { mutableStateOf("Папка") }

    val unknownSourcesSettings = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { /* User can press Install again after returning from settings. */ }

    LaunchedEffect(currentPath, reloadKey) {
        isLoading = true
        errorMessage = null
        try {
            files = repository.listFiles(File(currentPath))
        } catch (error: Exception) {
            files = emptyList()
            errorMessage = error.message ?: "Не удалось открыть каталог"
        } finally {
            isLoading = false
        }
    }

    fun goUp() {
        val parent = File(currentPath).absoluteFile.parentFile
        if (parent == null) onExit() else currentPath = parent.absolutePath
    }

    BackHandler {
        if (selectedFile != null) selectedFile = null
        else if (File(currentPath).absolutePath == File(initialPath).absolutePath) onExit() else goUp()
    }

    fun openExternally(file: File) {
        scope.launch {
            try {
                val readable = if (file.canRead()) file else repository.materializeForPlayback(file, File(context.cacheDir, "external-open/${file.name.hashCode()}-${file.name}"))
                val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", readable)
                val extension = file.extension.lowercase(Locale.ROOT)
                val mimeType = when (extension) {
                    "pdf" -> "application/pdf"
                    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                    else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
                }
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(viewIntent, "Open with"))
            } catch (error: ActivityNotFoundException) {
                dialogError = "Не знайдено зовнішній застосунок для цього типу файлу"
            } catch (error: Exception) {
                dialogError = error.message ?: "Не вдалося відкрити файл"
            }
        }
    }

    fun openRegularFile(file: File) {
        if (file.extension.equals("apk", ignoreCase = true)) {
            scope.launch {
                try {
                    val installable = if (file.canRead()) file else repository.materializeForPlayback(file, File(context.cacheDir, "apk-read/${file.name.hashCode()}-${file.name}"))
                    val metadata = ApkInstaller.inspect(context, installable)
                    apkDialog = installable to metadata
                } catch (error: Exception) {
                    dialogError = error.message ?: "Не удалось прочитать APK"
                }
            }
            return
        }
        val extension = file.extension.lowercase(Locale.ROOT)
        when (extension) {
            "zip", "rar" -> { onOpenArchive(file); return }
            "db", "sqlite", "sqlite3" -> { onOpenSql(file); return }
        }
        val internalViewer = when (extension) {
            "txt", "json", "xml", "kt", "md", "html", "sql" -> InternalViewer.TEXT
            "png", "jpg", "jpeg", "webp" -> InternalViewer.IMAGE
            "mp3", "wav", "ogg" -> InternalViewer.AUDIO
            "mp4", "m4v", "mov", "mkv", "webm", "3gp" -> InternalViewer.VIDEO
            else -> null
        }
        if (internalViewer != null) {
            onOpenInternalFile(file, internalViewer)
            return
        }
        openExternally(file)
    }

    fun beginAction(next: FileAction) {
        action = next
        textInput = if (next == FileAction.RENAME) selectedFile?.name.orEmpty() else ""
        destinationInput = if (next == FileAction.MOVE) currentPath else ""
    }

    fun performAction() {
        val op = action ?: return
        val item = selectedFile
        if ((op != FileAction.CREATE) && item == null) return
        val source = item
        val name = textInput.trim()
        if (op != FileAction.DELETE && name.isBlank()) {
            dialogError = "Введіть назву"
            return
        }
        scope.launch {
            try {
                when (op) {
                    FileAction.CREATE -> {
                        val target = File(currentPath, name)
                        if (name.contains('/') || name == "." || name == "..") throw IllegalArgumentException("Некоректна назва")
                        when (createType) {
                            "Папка" -> repository.createDirectory(target)
                            else -> {
                                repository.createFile(target)
                            }
                        }
                    }
                    FileAction.RENAME -> {
                        if (name.contains('/') || name == "." || name == "..") throw IllegalArgumentException("Некоректна назва")
                        repository.move(source!!, File(source.parentFile, name))
                    }
                    FileAction.COPY -> {
                        if (name.contains('/') || name == "." || name == "..") throw IllegalArgumentException("Некоректна назва")
                        repository.copy(source!!, File(source.parentFile, name))
                    }
                    FileAction.MOVE -> {
                        val destDir = File(destinationInput.trim()).absoluteFile
                        repository.move(source!!, File(destDir, source.name))
                    }
                    FileAction.DELETE -> repository.delete(source!!)
                }
                action = null
                selectedFile = null
                reloadKey++
            } catch (error: Exception) {
                dialogError = error.message ?: "Не вдалося виконати дію"
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Файлы") },
                    navigationIcon = {
                        IconButton(onClick = ::goUp) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "На уровень выше")
                        }
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(breadcrumbs(currentPath), key = { it.second }) { (label, path) ->
                            TextButton(onClick = { currentPath = path }) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            if (path != currentPath) Text("/", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (!isLoading && errorMessage == null) {
                ExtendedFloatingActionButton(
                    onClick = { createType = "Папка"; beginAction(FileAction.CREATE) },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Создать") },
                )
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            HorizontalDivider()
            when {
                isLoading -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator() }
                errorMessage != null -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(errorMessage.orEmpty(), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { reloadKey++ }) { Text("Повторить") }
                }
                files.isEmpty() -> Text("Папка пуста", modifier = Modifier.align(Alignment.CenterHorizontally).padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> LazyColumn(modifier = Modifier.weight(1f)) {
                    items(files, key = { it.absolutePath }) { file ->
                        ListItem(
                            headlineContent = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(when {
                                repository.isSymbolicLink(file) -> "Symbolic link (opening blocked)"
                                repository.isDirectory(file) -> "Folder"
                                else -> "${formatBytes(file.length())} · ${file.extension.ifBlank { "файл" }}"
                            }) },
                            leadingContent = { Icon(
                                imageVector = when {
                                    repository.isDirectory(file) && !repository.isSymbolicLink(file) -> Icons.Filled.Folder
                                    file.extension.equals("apk", ignoreCase = true) -> Icons.Filled.Android
                                    else -> Icons.Filled.InsertDriveFile
                                }, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp),
                            ) },
                            modifier = Modifier.combinedClickable(onClick = {
                                when {
                                    repository.isSymbolicLink(file) -> dialogError = "Opening symbolic links is blocked to prevent path escape"
                                    repository.isDirectory(file) -> currentPath = file.absolutePath
                                    else -> openRegularFile(file)
                                }
                            }, onLongClick = { selectedFile = file }),
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    selectedFile?.let { file ->
        ModalBottomSheet(onDismissRequest = { selectedFile = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(file.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                TextButton(onClick = {
                    selectedFile = null
                    when {
                        repository.isSymbolicLink(file) -> dialogError = "Opening symbolic links is blocked to prevent path escape"
                        repository.isDirectory(file) -> currentPath = file.absolutePath
                        else -> openRegularFile(file)
                    }
                }) { Text("Открыть") }
                if (!repository.isDirectory(file) && !repository.isSymbolicLink(file)) {
                    TextButton(onClick = { selectedFile = null; onOpenAsText(file) }) { Text("Открыть как текст / код") }
                    if (file.extension.equals("zip", true) || file.extension.equals("rar", true)) {
                        TextButton(onClick = { selectedFile = null; onOpenArchive(file) }) { Text("Извлечь / просмотреть архив") }
                    }
                    if (file.extension.lowercase(Locale.ROOT) in setOf("db", "sqlite", "sqlite3")) {
                        TextButton(onClick = { selectedFile = null; onOpenSql(file) }) { Text("Открыть в SQL Client") }
                    }
                    TextButton(onClick = { selectedFile = null; openExternally(file) }) { Text("Открыть с помощью…") }
                    if (file.extension.lowercase(Locale.ROOT) in setOf("pdf", "docx", "xlsx", "pptx")) {
                        Text("Для просмотра может понадобиться установить офисное приложение.", modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
                TextButton(onClick = { beginAction(FileAction.RENAME) }) { Text("Переименовать") }
                TextButton(onClick = { beginAction(FileAction.MOVE) }) { Text("Переместить") }
                TextButton(onClick = { beginAction(FileAction.COPY) }) { Text("Копіювати") }
                TextButton(onClick = { beginAction(FileAction.DELETE) }) { Text("Видалити") }
                TextButton(onClick = { propertiesFile = file; selectedFile = null }) { Text("Властивості") }
                Spacer(Modifier.padding(bottom = 12.dp))
            }
        }
    }

    action?.let { currentAction ->
        val create = currentAction == FileAction.CREATE
        AlertDialog(
            onDismissRequest = { action = null },
            title = { Text(when (currentAction) {
                FileAction.CREATE -> "Створити"
                FileAction.RENAME -> "Перейменувати"
                FileAction.MOVE -> "Перемістити"
                FileAction.COPY -> "Копіювати"
                FileAction.DELETE -> "Видалити?"
            }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        currentAction == FileAction.DELETE -> Text("Видалити «${selectedFile?.name}»? Цю дію не можна скасувати.")
                        currentAction == FileAction.MOVE -> {
                            Text("Перемістити «${selectedFile?.name}» до каталогу:")
                            OutlinedTextField(destinationInput, { destinationInput = it }, singleLine = true, label = { Text("Шлях призначення") })
                        }
                        else -> OutlinedTextField(textInput, { textInput = it }, singleLine = true, label = { Text(if (create) "Назва" else "Нове ім’я") })
                    }
                    if (create) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { createType = "Папка" }) { Text(if (createType == "Папка") "✓ Папка" else "Папка") }
                        TextButton(onClick = { createType = "Файл" }) { Text(if (createType == "Файл") "✓ Порожній файл" else "Порожній файл") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = ::performAction) { Text(if (currentAction == FileAction.DELETE) "Видалити" else "Готово") } },
            dismissButton = { TextButton(onClick = { action = null }) { Text("Отмена") } },
        )
    }

    propertiesFile?.let { file ->
        AlertDialog(
            onDismissRequest = { propertiesFile = null },
            title = { Text("Властивості") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Ім’я: ${file.name}")
                Text("Шлях: ${file.absolutePath}")
                Text("Type: ${if (repository.isDirectory(file)) "Folder" else file.extension.ifBlank { "file" }}")
                Text("Size: ${if (!repository.isDirectory(file)) formatBytes(file.length()) else "—"}")
                Text("Змінено: ${if (file.lastModified() > 0) java.text.DateFormat.getDateTimeInstance().format(file.lastModified()) else "невідомо"}")
                if (repository.isSymbolicLink(file)) Text("Symbolic link", color = MaterialTheme.colorScheme.error)
            } },
            confirmButton = { TextButton(onClick = { propertiesFile = null }) { Text("Закрити") } },
        )
    }

    apkDialog?.let { (file, metadata) ->
        AlertDialog(
            onDismissRequest = { apkDialog = null }, title = { Text("Установить приложение?") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(metadata.label, style = MaterialTheme.typography.titleMedium)
                Text("Пакет: ${metadata.packageName}")
                Text("Версия: ${metadata.versionName ?: "не указана"} (${metadata.versionCode})")
                Text("Размер APK: ${formatBytes(metadata.fileSizeBytes)}")
            } },
            confirmButton = { TextButton(onClick = {
                if (!ApkInstaller.canRequestUnknownSources(context)) {
                    try { unknownSourcesSettings.launch(ApkInstaller.unknownSourcesSettingsIntent(context)) }
                    catch (_: ActivityNotFoundException) { dialogError = "Не удалось открыть настройки установки неизвестных приложений" }
                } else scope.launch {
                    try { context.startActivity(ApkInstaller.createInstallIntent(context, file)); apkDialog = null }
                    catch (error: Exception) { dialogError = error.message ?: "Не удалось передать APK установщику" }
                }
            }) { Text("Установить") } },
            dismissButton = { TextButton(onClick = { apkDialog = null }) { Text("Отмена") } },
        )
    }

    dialogError?.let { message -> AlertDialog(
        onDismissRequest = { dialogError = null }, title = { Text("Не удалось выполнить действие") },
        text = { Text(message) }, confirmButton = { TextButton(onClick = { dialogError = null }) { Text("ОК") } },
    ) }
}

private fun breadcrumbs(path: String): List<Pair<String, String>> {
    val parts = path.split(File.separatorChar).filter { it.isNotBlank() }
    val result = mutableListOf("/" to File.separator)
    var current = File.separator
    parts.forEach { part ->
        current = if (current == File.separator) "$current$part" else "$current${File.separator}$part"
        result += part to current
    }
    return result
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = "B"
    for (next in units) {
        value /= 1024.0
        unit = next
        if (value < 1024.0 || next == units.last()) break
    }
    return String.format(Locale.getDefault(), "%.1f %s", value, unit)
}

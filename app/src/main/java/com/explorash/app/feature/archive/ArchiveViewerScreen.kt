package com.explorash.app.feature.archive

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveViewerScreen(
    archive: File,
    repository: ArchiveRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var entries by remember(archive.absolutePath) { mutableStateOf<List<ArchiveRepository.ArchiveEntry>>(emptyList()) }
    var destination by remember(archive.absolutePath) { mutableStateOf(archive.parentFile?.absolutePath.orEmpty()) }
    var busy by remember(archive.absolutePath) { mutableStateOf(true) }
    var extracting by remember { mutableStateOf(false) }
    var error by remember(archive.absolutePath) { mutableStateOf<String?>(null) }
    var notice by remember(archive.absolutePath) { mutableStateOf<String?>(null) }

    LaunchedEffect(archive.absolutePath) {
        busy = true
        try { entries = withContext(Dispatchers.IO) { repository.list(archive) } }
        catch (e: Exception) { error = e.message ?: "Не удалось прочитать архив" }
        finally { busy = false }
    }
    BackHandler(onBack = onBack)

    fun extractTo(path: String) {
        val target = path.trim()
        if (target.isBlank()) { error = "Укажите папку назначения"; return }
        scope.launch {
            extracting = true
            error = null
            notice = null
            try {
                val count = withContext(Dispatchers.IO) { repository.extract(archive, File(target)) }
                notice = "Извлечено файлов: $count"
            } catch (e: Exception) {
                error = e.message ?: "Не удалось распаковать архив"
            } finally { extracting = false }
        }
    }

    Scaffold(modifier = modifier, containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text(archive.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Назад") } },
            actions = { Text("${entries.size} элементов · ${archive.extension.uppercase(Locale.ROOT)}", modifier = Modifier.padding(end = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { innerPadding ->
    Column(Modifier.fillMaxSize().padding(innerPadding).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider()
        when {
            busy -> Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            entries.isEmpty() && error == null -> Text("Архив пуст", modifier = Modifier.weight(1f).padding(16.dp))
            else -> LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(entries, key = { "${it.name}:${it.isDirectory}:${it.sizeBytes}" }) { entry ->
                    ListItem(
                        leadingContent = { Icon(if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.InsertDriveFile, contentDescription = null) },
                        headlineContent = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { if (!entry.isDirectory) Text(formatSize(entry.sizeBytes)) },
                    )
                    HorizontalDivider()
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        notice?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
        Button(onClick = { extractTo(archive.absoluteFile.parentFile?.absolutePath.orEmpty()) }, enabled = !busy && !extracting, modifier = Modifier.fillMaxWidth()) {
            if (extracting) CircularProgressIndicator(Modifier.padding(end = 8.dp), strokeWidth = 2.dp)
            Text("Распаковать сюда")
        }
        OutlinedTextField(
            value = destination,
            onValueChange = { destination = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Папка назначения") },
            singleLine = true,
        )
        Button(onClick = { extractTo(destination) }, enabled = !busy && !extracting, modifier = Modifier.fillMaxWidth()) {
            Text("Распаковать в…")
        }
    }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes < 0L -> "Размер неизвестен"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    else -> "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
}

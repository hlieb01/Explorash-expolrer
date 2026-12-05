package com.explorash.app.feature.sql

import android.database.sqlite.SQLiteDatabase
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.explorash.app.core.fs.FileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SqlClientScreen(
    databaseFile: File,
    repository: FileRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember(databaseFile.absolutePath) {
        mutableStateOf("SELECT name, type FROM sqlite_master ORDER BY type, name LIMIT 100")
    }
    var output by remember(databaseFile.absolutePath) { mutableStateOf("Enter a read-only SELECT, WITH, or PRAGMA query.") }
    var error by remember(databaseFile.absolutePath) { mutableStateOf<String?>(null) }
    var running by remember(databaseFile.absolutePath) { mutableStateOf(false) }

    BackHandler(onBack = onBack)
    fun runQuery() {
        val sql = query.trim().trimEnd(';')
        if (sql.isBlank() || !Regex("^(SELECT|WITH|PRAGMA)\\b", RegexOption.IGNORE_CASE).containsMatchIn(sql)) {
            error = "This read-only client accepts SELECT, WITH, or PRAGMA statements only."
            return
        }
        scope.launch {
            running = true
            error = null
            try {
                output = withContext(Dispatchers.IO) {
                    val readable = if (databaseFile.isFile && databaseFile.canRead()) databaseFile else
                        repository.materializeForPlayback(databaseFile, File(context.cacheDir, "sql-cache/${databaseFile.name.hashCode()}-${databaseFile.name}"))
                    val db = SQLiteDatabase.openDatabase(readable.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                    try {
                        db.rawQuery(sql, null).use { cursor ->
                            val text = StringBuilder()
                            val columns = cursor.columnNames
                            text.append(columns.joinToString(" | ")).append('\n')
                            text.append(columns.joinToString(" | ") { "—".repeat(it.length.coerceIn(1, 20)) }).append('\n')
                            var rowCount = 0
                            var truncated = false
                            while (cursor.moveToNext()) {
                                if (rowCount >= MAX_ROWS) { truncated = true; break }
                                text.append((0 until cursor.columnCount).joinToString(" | ") { index ->
                                    when (cursor.getType(index)) {
                                        android.database.Cursor.FIELD_TYPE_NULL -> "NULL"
                                        android.database.Cursor.FIELD_TYPE_BLOB -> "<BLOB ${cursor.getBlob(index).size} bytes>"
                                        else -> cursor.getString(index).orEmpty().replace("\n", "\\n").take(MAX_CELL_CHARS)
                                    }
                                }).append('\n')
                                rowCount++
                                if (text.length >= MAX_OUTPUT_CHARS) { truncated = true; break }
                            }
                            if (truncated) text.append("\nOutput truncated at $MAX_ROWS rows / $MAX_OUTPUT_CHARS characters.\n")
                            text.toString().take(MAX_OUTPUT_CHARS)
                        }
                    } finally { db.close() }
                }
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
                output = ""
            } finally { running = false }
        }
    }

    Scaffold(modifier = modifier, containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Column { Text(databaseFile.name); Text("SQLite · read only", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { innerPadding ->
    Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Queries do not modify the database. Use SELECT, WITH or PRAGMA.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("SQL query") },
            minLines = 3,
            maxLines = 7,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        )
        Button(onClick = ::runQuery, enabled = !running, modifier = Modifier.fillMaxWidth()) {
            if (running) CircularProgressIndicator(Modifier.padding(end = 8.dp), strokeWidth = 2.dp)
            Text(if (running) "Running…" else "Run query")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Surface(modifier = Modifier.fillMaxWidth().weight(1f), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
                BasicTextField(
                    value = output,
                    onValueChange = {},
                    readOnly = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
            }
        }
    }
    }
}

private const val MAX_ROWS = 500
private const val MAX_CELL_CHARS = 2_000
private const val MAX_OUTPUT_CHARS = 200_000

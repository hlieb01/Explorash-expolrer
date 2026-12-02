package com.explorash.app.feature.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.explorash.app.core.fs.FileRepository
import java.io.File

@Composable
fun TextEditorScreen(file: File, repository: FileRepository, onBack: () -> Unit) {
    var text by remember(file.absolutePath) { mutableStateOf("") }
    var isLoading by remember(file.absolutePath) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var dirty by remember { mutableStateOf(false) }
    var showBackConfirmation by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(file.absolutePath) {
        isLoading = true
        error = null
        try {
            text = repository.readText(file)
        } catch (e: Exception) {
            error = e.message ?: "Не вдалося прочитати файл"
        } finally {
            isLoading = false
        }
    }

    fun requestBack() {
        if (dirty) showBackConfirmation = true else onBack()
    }
    BackHandler(onBack = ::requestBack)

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(file.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Button(enabled = dirty && !isLoading, onClick = {
                scope.launch {
                    try {
                        repository.writeText(file, text)
                        dirty = false
                        error = null
                    } catch (e: Exception) {
                        error = e.message ?: "Не вдалося зберегти файл"
                    }
                }
            }) { Text("Зберегти") }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (isLoading) Text("Завантаження…") else BasicTextField(
            value = text,
            onValueChange = { text = it; dirty = true },
            modifier = Modifier.fillMaxWidth().weight(1f),
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontFamily = FontFamily.Monospace),
        )
    }

    if (showBackConfirmation) AlertDialog(
        onDismissRequest = { showBackConfirmation = false },
        title = { Text("Незбережені зміни") },
        text = { Text("Вийти без збереження змін?") },
        confirmButton = { TextButton(onClick = onBack) { Text("Вийти") } },
        dismissButton = { TextButton(onClick = { showBackConfirmation = false }) { Text("Залишитися") } },
    )
}

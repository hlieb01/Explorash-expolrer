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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.explorash.app.core.fs.FileRepository
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun TextEditorScreen(file: File, repository: FileRepository, onBack: () -> Unit) {
    var text by remember(file.absolutePath) { mutableStateOf("") }
    var isLoading by remember(file.absolutePath) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var dirty by remember { mutableStateOf(false) }
    var showBackConfirmation by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val syntax = remember(file.extension) { SyntaxHighlightTransformation(file.extension.lowercase(Locale.ROOT)) }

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
            visualTransformation = syntax,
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

private class SyntaxHighlightTransformation(private val extension: String) : VisualTransformation {
    private val pattern = Regex(
        "(?<comment>//[^\\n]*|/\\*[\\s\\S]*?\\*/|<!--[\\s\\S]*?-->)" +
            "|(?<string>\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*')" +
            "|(?<tag><\\/?[A-Za-z][A-Za-z0-9:_-]*)" +
            "|(?<keyword>\\b(?:abstract|as|break|class|const|continue|data|else|enum|false|for|fun|if|import|in|interface|is|let|object|open|override|package|private|public|return|static|suspend|this|throw|true|try|val|var|when|while|SELECT|FROM|WHERE|JOIN|ORDER|BY|LIMIT|PRAGMA)\\b)" +
            "|(?<number>\\b\\d+(?:\\.\\d+)?\\b)",
        RegexOption.IGNORE_CASE,
    )

    override fun filter(text: AnnotatedString): TransformedText {
        if (extension !in setOf("json", "xml", "kt", "html")) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val builder = AnnotatedString.Builder()
        builder.append(text)
        pattern.findAll(text.text).forEach { match ->
            val color = when {
                match.groups["comment"] != null -> Color(0xFF78909C)
                match.groups["string"] != null -> Color(0xFF6A9F35)
                match.groups["tag"] != null -> Color(0xFF42A5F5)
                match.groups["keyword"] != null -> Color(0xFFAB47BC)
                match.groups["number"] != null -> Color(0xFFFFA726)
                else -> return@forEach
            }
            builder.addStyle(SpanStyle(color = color), match.range.first, match.range.last + 1)
        }
        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }
}

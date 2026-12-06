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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.explorash.app.R
import com.explorash.app.core.fs.FileRepository
import com.explorash.app.feature.syntax.HighlightRule
import com.explorash.app.feature.syntax.SyntaxHighlightStoreRepository
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextEditorScreen(file: File, repository: FileRepository, onBack: () -> Unit, modifier: Modifier = Modifier) {
    var text by remember(file.absolutePath) { mutableStateOf("") }
    var isLoading by remember(file.absolutePath) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var dirty by remember { mutableStateOf(false) }
    var showBackConfirmation by remember { mutableStateOf(false) }
    var installedRules by remember(file.absolutePath) { mutableStateOf<List<HighlightRule>?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val syntax = remember(file.extension) { SyntaxHighlightTransformation(file.extension.lowercase(Locale.ROOT)) }

    LaunchedEffect(file.absolutePath) {
        isLoading = true
        error = null
        try {
            text = repository.readText(file)
            installedRules = SyntaxHighlightStoreRepository(context).findInstalledRules(file.name)?.rules
        } catch (e: Exception) {
            error = e.message ?: context.getString(R.string.m3d_file_read_error)
            installedRules = null
        } finally {
            isLoading = false
        }
    }

    fun requestBack() {
        if (dirty) showBackConfirmation = true else onBack()
    }
    BackHandler(onBack = ::requestBack)

    Scaffold(modifier = modifier, containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text(file.name, maxLines = 1) }, navigationIcon = { IconButton(onClick = ::requestBack) { Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.m3d_back)) } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { innerPadding ->
    Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(enabled = dirty && !isLoading, onClick = {
                scope.launch {
                    try {
                        repository.writeText(file, text)
                        dirty = false
                        error = null
                    } catch (e: Exception) {
                        error = e.message ?: context.getString(R.string.m3d_file_save_error)
                    }
                }
            }) { Text(stringResource(R.string.m3d_save)) }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (isLoading) Text(stringResource(R.string.m3d_loading)) else BasicTextField(
            value = text,
            onValueChange = { text = it; dirty = true },
            modifier = Modifier.fillMaxWidth().weight(1f),
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontFamily = FontFamily.Monospace),
            visualTransformation = syntax.withInstalledRules(installedRules),
        )
    }
    }

    if (showBackConfirmation) AlertDialog(
        onDismissRequest = { showBackConfirmation = false },
        title = { Text(stringResource(R.string.m3d_unsaved_changes)) },
        text = { Text(stringResource(R.string.m3d_exit_without_saving)) },
        confirmButton = { TextButton(onClick = onBack) { Text(stringResource(R.string.m3d_exit)) } },
        dismissButton = { TextButton(onClick = { showBackConfirmation = false }) { Text(stringResource(R.string.m3d_stay)) } },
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

    fun withInstalledRules(rules: List<HighlightRule>?): VisualTransformation =
        if (rules.isNullOrEmpty()) this else InstalledRulesTransformation(rules)
}

/** Remote rule data selects only fixed local expressions; it cannot provide regex source. */
private class InstalledRulesTransformation(private val rules: List<HighlightRule>) : VisualTransformation {
    private val safePatterns = mapOf(
        "commentHash" to Regex("#[^\\n]*"),
        "commentDoubleSlash" to Regex("//[^\\n]*"),
        "commentBlock" to Regex("/\\*[\\s\\S]*?\\*/"),
        "stringDouble" to Regex("\"(?:\\\\.|[^\"\\\\])*\""),
        "stringSingle" to Regex("'(?:\\\\.|[^'\\\\])*'"),
        "section" to Regex("^\\s*\\[[^\\]\\n]+\\]", RegexOption.MULTILINE),
        "keyValue" to Regex("^[ \\t]*[A-Za-z_][A-Za-z0-9_.-]*(?=\\s*(?:=|:))", RegexOption.MULTILINE),
        "keyword" to Regex("\\b(?:abstract|as|break|class|const|continue|data|else|enum|for|fun|if|import|in|interface|is|let|object|return|suspend|throw|try|val|var|when|while)\\b"),
        "number" to Regex("\\b-?\\d+(?:\\.\\d+)?\\b"),
        "boolean" to Regex("\\b(?:true|false|null|yes|no)\\b", RegexOption.IGNORE_CASE),
        "xmlTag" to Regex("</?[A-Za-z][A-Za-z0-9:_-]*"),
    )

    override fun filter(text: AnnotatedString): TransformedText {
        val builder = AnnotatedString.Builder().apply { append(text) }
        rules.forEach { rule ->
            val regex = safePatterns[rule.token] ?: return@forEach
            val color = runCatching { Color(android.graphics.Color.parseColor(rule.color)) }.getOrNull() ?: return@forEach
            regex.findAll(text.text).forEach { match ->
                builder.addStyle(SpanStyle(color = color), match.range.first, match.range.last + 1)
            }
        }
        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }
}

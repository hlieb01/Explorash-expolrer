package com.explorash.app.feature.syntax

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

private const val RAW_BUNDLE_BASE_URL =
    "https://raw.githubusercontent.com/hlieb01/explorash-syntax-hightlight-v1/main"

/** The repository returns a URL, but normalize its manifest-relative suffix at the UI boundary. */
private fun normalizedIconUrl(iconUrl: String): String {
    val relativePath = iconUrl.trim()
        .removePrefix("$RAW_BUNDLE_BASE_URL/")
        .removePrefix(RAW_BUNDLE_BASE_URL)
        .trimStart('/')
    return "$RAW_BUNDLE_BASE_URL/$relativePath"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SyntaxHighlightStoreScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember(context) { SyntaxHighlightStoreRepository(context) }
    val bundles = remember { mutableStateListOf<SyntaxHighlightBundle>() }
    val installed = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var operation by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                val fresh = repository.fetchManifest()
                bundles.clear()
                bundles.addAll(fresh)
                installed.clear()
                fresh.forEach { bundle -> if (repository.isInstalled(bundle)) installed.add(bundle.id) }
            } catch (e: Exception) {
                error = e.message?.let { "Could not load the syntax bundle manifest: $it" }
                    ?: "Could not load the syntax bundle manifest. Check your connection and retry."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Syntax Highlight Store") },
                actions = {
                    IconButton(onClick = { refresh() }, enabled = !loading) {
                        if (loading) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refetch Manifest")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loading && bundles.isEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator()
                }
                Text("Loading available syntax bundles…", style = MaterialTheme.typography.bodyMedium)
            }
            error?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Button(enabled = !loading, onClick = { refresh() }) { Text("Retry") }
            }
            if (!loading && error == null && bundles.isEmpty()) {
                Text("No syntax bundles are currently listed. Use the refresh button to check again.", style = MaterialTheme.typography.bodyMedium)
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 280.dp),
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(bundles, key = { it.id }) { bundle ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AsyncImage(
                                    model = normalizedIconUrl(bundle.iconUrl),
                                    contentDescription = "${bundle.title} icon",
                                    modifier = Modifier.size(52.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(bundle.title, style = MaterialTheme.typography.titleMedium)
                                    Text(bundle.description, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            Text(
                                "File types: ${bundle.highlights.map { it.fileType }.distinct().joinToString()}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            val isInstalled = bundle.id in installed
                            Button(
                                enabled = !isInstalled && operation != bundle.id,
                                onClick = {
                                    scope.launch {
                                        operation = bundle.id
                                        error = null
                                        try {
                                            repository.install(bundle)
                                            if (bundle.id !in installed) installed.add(bundle.id)
                                        } catch (e: Exception) {
                                            error = "Could not install ${bundle.title}: ${e.message ?: "download or validation failed"}"
                                        } finally {
                                            operation = null
                                        }
                                    }
                                },
                            ) {
                                Text(when {
                                    isInstalled -> "Installed"
                                    operation == bundle.id -> "Installing…"
                                    else -> "Install"
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

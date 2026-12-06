package com.explorash.app.ui.settings

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import coil3.compose.AsyncImage
import com.explorash.app.MainActivity
import com.explorash.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VektorWorkshopScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selected by remember { mutableStateOf(AppIconController.current(context)) }
    var remoteIcons by remember { mutableStateOf<List<RemoteVectorIcon>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    fun refreshCatalog() {
        scope.launch {
            loading = true
            loadError = null
            try {
                remoteIcons = withContext(Dispatchers.IO) { VektorWorkshopRepository.fetch() }
            } catch (error: Exception) {
                remoteIcons = emptyList()
                loadError = error.message ?: "Network error"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { refreshCatalog() }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.m4_vektor_workshop)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.m3a_up))
                    }
                },
                actions = {
                    IconButton(onClick = ::refreshCatalog, enabled = !loading) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.m4_refresh_catalog))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 148.dp),
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.m4_builtin_icons), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.m3g_app_icon_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(AppIconChoice.entries, key = { it.name }) { choice ->
                val isSelected = selected == choice
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        AppIconController.set(context, choice)
                        selected = choice
                    },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Image(
                            painter = painterResource(choice.drawableRes),
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                        )
                        Text(stringResource(choice.titleRes), style = MaterialTheme.typography.titleSmall)
                        if (isSelected) Text(
                            stringResource(R.string.m4_icon_active),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        ) else OutlinedButton(
                            onClick = {
                                AppIconController.set(context, choice)
                                selected = choice
                            },
                        ) { Text(stringResource(R.string.m4_use_icon)) }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.m4_remote_icons), style = MaterialTheme.typography.titleMedium)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                when {
                    loading -> Text(stringResource(R.string.m4_catalog_loading))
                    loadError != null -> Text(
                        stringResource(R.string.m4_catalog_error, loadError.orEmpty()),
                        color = MaterialTheme.colorScheme.error,
                    )
                    remoteIcons.isEmpty() -> Text(stringResource(R.string.m4_catalog_empty))
                    else -> Text(
                        stringResource(R.string.m4_catalog_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(remoteIcons, key = { it.id }) { icon ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AsyncImage(
                            model = icon.imageUrl,
                            contentDescription = icon.name,
                            modifier = Modifier.size(64.dp),
                        )
                        Text(icon.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Button(onClick = {
                            scope.launch {
                                try {
                                    val bitmap = withContext(Dispatchers.IO) { downloadIcon(icon.imageUrl) }
                                    val intent = Intent(context, MainActivity::class.java).apply {
                                        action = "${context.packageName}.REMOTE_ICON_SHORTCUT"
                                        data = Uri.parse("explorash://shortcut/${icon.id}")
                                        putExtra("remote_icon_id", icon.id)
                                    }
                                    val shortcut = ShortcutInfoCompat.Builder(context, "remote_icon_${icon.id}")
                                        .setShortLabel(icon.name.take(25))
                                        .setLongLabel(icon.name.take(50))
                                        .setIcon(IconCompat.createWithBitmap(bitmap))
                                        .setIntent(intent)
                                        .build()
                                    val accepted = ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
                                    snackbarHostState.showSnackbar(
                                        context.getString(if (accepted) R.string.m4_pin_requested else R.string.m4_pin_failed),
                                    )
                                } catch (error: Exception) {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.m4_pin_error, error.message ?: "Network error"),
                                    )
                                }
                            }
                        }) {
                            Icon(Icons.Filled.PushPin, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.m4_pin_shortcut), modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun downloadIcon(url: String): Bitmap {
    require(url.startsWith("https://", ignoreCase = true)) { "Only HTTPS icon URLs are supported" }
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 10_000
        instanceFollowRedirects = true
    }
    try {
        val status = connection.responseCode
        if (status !in 200..299) throw IllegalStateException("HTTP $status")
        val contentLength = connection.contentLength
        if (contentLength > MAX_ICON_BYTES) throw IllegalStateException("Icon image is too large")
        val bytes = connection.inputStream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_ICON_BYTES) throw IllegalStateException("Icon image is too large")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalStateException("Unsupported image format")
        if (bounds.outWidth > 4096 || bounds.outHeight > 4096) throw IllegalStateException("Icon dimensions are too large")
        val sample = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 512)
        val bitmap = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: throw IllegalStateException("Could not decode icon image")
        return bitmap
    } finally {
        connection.disconnect()
    }
}

private const val MAX_ICON_BYTES = 4 * 1024 * 1024

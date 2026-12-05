package com.explorash.app.feature.privileged

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import rikka.shizuku.Shizuku
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SHIZUKU_PERMISSION_REQUEST_CODE = 7241

/** Status-only by default: permission is requested solely after the user presses the button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivilegedAccessStatusScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shizukuRunning by remember { mutableStateOf(false) }
    var shizukuGranted by remember { mutableStateOf(false) }
    var rootAvailable by remember { mutableStateOf<Boolean?>(null) }
    var rootFallback by remember { mutableStateOf(PrivilegedAccessPreferences.rootFallbackEnabled(context)) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        shizukuRunning = try { Shizuku.pingBinder() } catch (_: Exception) { false }
        shizukuGranted = shizukuRunning && try { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED } catch (_: Exception) { false }
        message = when {
            !shizukuRunning -> "Shizuku service is unavailable"
            !shizukuGranted -> "Shizuku permission has not been granted"
            else -> null
        }
    }
    LaunchedEffect(Unit) {
        refresh()
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text("Privileged access") }) }
    ) { innerPadding ->
        Column(
            modifier = Modifier.padding(innerPadding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("/", "storage", "/", "emulated", "/", "0", "/").forEach { segment ->
                    Text(segment, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            StatusCard("Shizuku · ADB/shell (не Root)", when {
                !shizukuRunning -> "Unavailable"
                shizukuGranted -> "Ready (ADB shell identity; Root не предоставляется)"
                else -> "Available; permission required"
            })
            StatusCard("Root (libsu)", when (rootAvailable) {
                true -> "Available"
                false -> "Unavailable or denied"
                null -> "Not checked"
            })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (shizukuRunning && !shizukuGranted) {
                        try {
                            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
                            message = "Shizuku permission request opened"
                        } catch (e: Exception) { message = e.message ?: "Permission request failed" }
                    } else refresh()
                }, enabled = shizukuRunning && !shizukuGranted) { Text("Request Shizuku permission") }
                OutlinedButton(onClick = {
                    refresh()
                    message = "Status refreshed"
                }) { Text("Refresh") }
            }
            Button(onClick = {
                scope.launch {
                    rootAvailable = withContext(Dispatchers.IO) {
                        runCatching { RootPrivilegedFileManager().availability().available }.getOrDefault(false)
                    }
                    message = if (rootAvailable == true) "Root is available" else "Root is unavailable or permission was denied"
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Check root") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Use Root for restricted-file fallback", modifier = Modifier.weight(1f))
                Switch(checked = rootFallback, enabled = rootAvailable == true, onCheckedChange = {
                    rootFallback = it
                    PrivilegedAccessPreferences.setRootFallbackEnabled(context, it)
                })
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            when {
                shizukuRunning && shizukuGranted -> Text(
                    "Shizuku готов: разрешение выдано для ADB/shell-доступа. Root для работы Shizuku не требуется.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                !shizukuRunning -> Text(
                    "Shizuku неактивен. Запустите Shizuku через поддерживаемый способ (например, Wireless debugging или ADB) и обновите статус. Root — отдельный добровольный fallback.",
                    style = MaterialTheme.typography.bodySmall
                )
                else -> Text(
                    "Shizuku доступен, но разрешение приложению ещё не выдано. Нажмите Request Shizuku permission; Root не требуется.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun StatusCard(title: String, status: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(status, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

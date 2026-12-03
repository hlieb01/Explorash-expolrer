package com.explorash.app.feature.privileged

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
    Column(modifier = modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Privileged access", style = MaterialTheme.typography.headlineSmall)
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
                scope.launch {
                    rootAvailable = withContext(Dispatchers.IO) { runCatching { RootPrivilegedFileManager().availability().available }.getOrDefault(false) }
                    message = if (rootAvailable == true) "Root is available" else "Root is unavailable or permission was denied"
                }
            }) { Text("Check root") }
            OutlinedButton(onClick = {
                refresh()
                message = "Status refreshed"
            }) { Text("Refresh") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Use Root for restricted-file fallback", modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = rootFallback, enabled = rootAvailable == true, onCheckedChange = {
                rootFallback = it
                PrivilegedAccessPreferences.setRootFallbackEnabled(context, it)
            })
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text("Shizuku использует ADB/shell-идентификатор, а не Root. Доступ к Android/data и Android/obb не гарантирован.", style = MaterialTheme.typography.bodySmall)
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

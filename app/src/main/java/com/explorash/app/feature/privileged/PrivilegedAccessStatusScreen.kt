package com.explorash.app.feature.privileged

import android.content.pm.PackageManager
import com.explorash.app.R
import androidx.compose.ui.res.stringResource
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
            !shizukuRunning -> context.getString(R.string.m3a_shizuku_unavailable_msg)
            !shizukuGranted -> context.getString(R.string.m3a_shizuku_no_permission)
            else -> null
        }
    }
    LaunchedEffect(Unit) {
        refresh()
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text("${stringResource(R.string.m3a_priv_title)}") }) }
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
            StatusCard("${stringResource(R.string.m3a_shizuku_title)}", when {
                !shizukuRunning -> "${stringResource(R.string.m3a_unavailable)}"
                shizukuGranted -> "${stringResource(R.string.m3a_shizuku_ready)}"
                else -> "${stringResource(R.string.m3a_permission_required)}"
            })
            StatusCard("${stringResource(R.string.m3a_root_title)}", when (rootAvailable) {
                true -> stringResource(R.string.m3a_available)
                false -> "${stringResource(R.string.m3a_root_denied)}"
                null -> "${stringResource(R.string.m3a_not_checked)}"
            })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (shizukuRunning && !shizukuGranted) {
                        try {
                            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
                            message = context.getString(R.string.m3a_request_perm_opened)
                        } catch (e: Exception) { message = e.message ?: context.getString(R.string.m3a_permission_failed) }
                    } else refresh()
                }, enabled = shizukuRunning && !shizukuGranted) { Text("${stringResource(R.string.m3a_request_perm)}") }
                OutlinedButton(onClick = {
                    refresh()
                    message = context.getString(R.string.m3a_status_refreshed)
                }) { Text("${stringResource(R.string.m3a_refresh)}") }
            }
            Button(onClick = {
                scope.launch {
                    rootAvailable = withContext(Dispatchers.IO) {
                        runCatching { RootPrivilegedFileManager().availability().available }.getOrDefault(false)
                    }
                    message = if (rootAvailable == true) context.getString(R.string.m3a_root_available) else context.getString(R.string.m3a_root_unavailable)
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("${stringResource(R.string.m3a_check_root)}") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${stringResource(R.string.m3a_root_fallback)}", modifier = Modifier.weight(1f))
                Switch(checked = rootFallback, enabled = rootAvailable == true, onCheckedChange = {
                    rootFallback = it
                    PrivilegedAccessPreferences.setRootFallbackEnabled(context, it)
                })
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            when {
                shizukuRunning && shizukuGranted -> Text(
                    "${stringResource(R.string.m3a_shizuku_ready_note)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                !shizukuRunning -> Text(
                    "${stringResource(R.string.m3a_shizuku_inactive_note)}",
                    style = MaterialTheme.typography.bodySmall
                )
                else -> Text(
                    "${stringResource(R.string.m3a_shizuku_request_note)}",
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

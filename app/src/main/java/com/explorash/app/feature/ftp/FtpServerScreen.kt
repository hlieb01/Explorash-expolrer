package com.explorash.app.feature.ftp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FtpServerScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by FtpServerStatus.state.collectAsState()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("FTP") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("←") }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("FTP server", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Встроенный FTP-сервер запускается только после нажатия Start. Домашняя папка: ${FtpServerService.FTP_HOME}")

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(
                    "Предупреждение: обычный FTP не шифрует пароли или данные. Запускайте сервер только в доверенной локальной сети (trusted LAN); не используйте в публичных сетях или через интернет.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (!state.running) {
                Button(onClick = { FtpServerService.start(context) }, modifier = Modifier.fillMaxWidth()) { Text("Start FTP server") }
                state.error?.let { Text("Ошибка запуска: $it", color = MaterialTheme.colorScheme.error) }
            } else {
                OutlinedButton(onClick = { FtpServerService.stop(context) }, modifier = Modifier.fillMaxWidth()) { Text("Stop server") }
                val url = state.address?.let { "ftp://$it:${FtpServerService.FTP_PORT}/" } ?: "IPv4-адрес не обнаружен"
                Credential("URL", url)
                Credential("Username", state.username ?: FtpServerService.FTP_USERNAME)
                Credential("Password (только этот запуск)", state.password ?: "Подготовка…")
                Text(
                    "IPv4: ${state.address ?: "не обнаружен — проверьте подключение к Wi-Fi/LAN"}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("FTP порт: ${FtpServerService.FTP_PORT} · Passive data ports: ${FtpServerService.PASSIVE_PORT_RANGE}", style = MaterialTheme.typography.bodySmall)
                Text("Аккаунт anonymous отключён. Сервер доступен, пока активна постоянная нотификация.", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun Credential(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

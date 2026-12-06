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
import androidx.compose.ui.res.stringResource
import com.explorash.app.R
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
                title = { Text(stringResource(R.string.m3b_ftp_server_title)) },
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
            Text(stringResource(R.string.m3b_ftp_server_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.m3b_ftp_intro, FtpServerService.FTP_HOME))

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(
                    stringResource(R.string.m3b_ftp_warning),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (!state.running) {
                Button(onClick = { FtpServerService.start(context) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.m3b_ftp_start)) }
                state.error?.let { Text(stringResource(R.string.m3b_ftp_start_error, it), color = MaterialTheme.colorScheme.error) }
            } else {
                OutlinedButton(onClick = { FtpServerService.stop(context) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.m3b_ftp_stop)) }
                val url = state.address?.let { "ftp://$it:${FtpServerService.FTP_PORT}/" } ?: stringResource(R.string.m3b_ftp_ipv4_not_found)
                Credential(stringResource(R.string.m3b_ftp_url_label), url)
                Credential(stringResource(R.string.m3b_ftp_username_label), state.username ?: FtpServerService.FTP_USERNAME)
                Credential(stringResource(R.string.m3b_ftp_password_session), state.password ?: stringResource(R.string.m3b_ftp_preparing))
                Text(
                    stringResource(R.string.m3b_ftp_ipv4_line, state.address ?: stringResource(R.string.m3b_ftp_ipv4_connection_hint)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(stringResource(R.string.m3b_ftp_ports, FtpServerService.FTP_PORT, FtpServerService.PASSIVE_PORT_RANGE), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.m3b_ftp_anonymous_disabled), style = MaterialTheme.typography.bodySmall)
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

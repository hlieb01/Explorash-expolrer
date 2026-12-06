package com.explorash.app.feature.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.explorash.app.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Changelog prompt; [onInstall] is owned by the host and may enqueue an APK download. */
@Composable
fun UpdateAvailableDialog(
    update: UpdateInfo,
    onDismiss: () -> Unit,
    onInstall: (UpdateInfo) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.m3b_update_title, update.versionName)) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text(update.changelog.ifBlank { stringResource(R.string.m3b_update_changelog_missing) })
            }
        },
        confirmButton = {
            TextButton(onClick = { onInstall(update) }) { Text(stringResource(R.string.m3b_update_install)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.m3b_update_later)) }
        },
    )
}

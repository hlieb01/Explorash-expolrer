package com.explorash.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.explorash.app.ui.theme.ExplorashThemeMode
import com.explorash.app.ui.theme.ExplorashThemePreferences

/** Settings destination content; route to this screen from the app's existing navigation. */
@Composable
fun ThemeSettingsScreen(modifier: Modifier = Modifier, onOpenSyntaxStore: () -> Unit = {}) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(ExplorashThemePreferences.get(context)) }

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
            Text(
                "Выберите цветовую схему приложения",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            ExplorashThemeMode.entries.forEach { mode ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        selected = mode
                        ExplorashThemePreferences.set(context, mode)
                    },
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected == mode) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text(mode.title, style = MaterialTheme.typography.titleSmall)
                            Text(mode.description, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (mode == ExplorashThemeMode.MATERIAL_YOU) {
                                Text(
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
                                        "Доступно с Android 12 (API 31)"
                                    else "На Android 11 используется палитра Classic Cyan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        RadioButton(selected = selected == mode, onClick = {
                            selected = mode
                            ExplorashThemePreferences.set(context, mode)
                        })
                    }
                }
            }
            OutlinedButton(onClick = onOpenSyntaxStore, modifier = Modifier.fillMaxWidth()) {
                Text("Syntax Highlight Store")
            }
    }
}

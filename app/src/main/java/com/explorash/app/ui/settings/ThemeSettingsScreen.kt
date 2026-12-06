package com.explorash.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.explorash.app.R
import com.explorash.app.ui.theme.ExplorashThemeMode
import com.explorash.app.ui.theme.ExplorashThemePreferences

/** Settings destination content; route to this screen from the app's existing navigation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSettingsScreen(
    modifier: Modifier = Modifier,
    onOpenSyntaxStore: () -> Unit = {},
    onOpenLangWorkshop: () -> Unit = {},
    onOpenVektorWorkshop: () -> Unit = {},
    selectedLanguage: String = "en",
) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(ExplorashThemePreferences.get(context)) }
    var selectedIcon by remember { mutableStateOf(AppIconController.current(context)) }
    var adbInstalled by remember { mutableStateOf(ExplorashAdbIntegration.isInstalled(context)) }
    var adbLaunchError by remember { mutableStateOf<Int?>(null) }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.m3g_settings)) }) },
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.m3g_theme_prompt),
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
                            Text(stringResource(mode.titleRes), style = MaterialTheme.typography.titleSmall)
                            Text(
                                stringResource(mode.descriptionRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (mode == ExplorashThemeMode.MATERIAL_YOU) {
                                Text(
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
                                        stringResource(R.string.m3g_material_you_android12)
                                    else stringResource(R.string.m3g_material_you_android11),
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

            Text(stringResource(R.string.m3g_app_icon_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.m3g_app_icon_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.m4_icon_active_named, stringResource(selectedIcon.titleRes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onOpenVektorWorkshop, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.m4_vektor_workshop))
            }

            if (adbInstalled) {
                OutlinedButton(
                    onClick = {
                        when (ExplorashAdbIntegration.launchConsole(context)) {
                            ExplorashAdbIntegration.LaunchResult.STARTED -> adbLaunchError = null
                            ExplorashAdbIntegration.LaunchResult.NOT_INSTALLED -> {
                                adbInstalled = false
                                adbLaunchError = null
                            }
                            ExplorashAdbIntegration.LaunchResult.NO_LAUNCH_ACTIVITY ->
                                adbLaunchError = R.string.m5_adb_no_activity
                            ExplorashAdbIntegration.LaunchResult.FAILED ->
                                adbLaunchError = R.string.m5_adb_launch_failed
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.m5_switch_to_adb)) }
                adbLaunchError?.let { errorRes ->
                    Text(
                        stringResource(errorRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            OutlinedButton(onClick = onOpenSyntaxStore, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.m3g_syntax_store))
            }
            OutlinedButton(onClick = onOpenLangWorkshop, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.m3g_lang_workshop))
            }
            Text(
                stringResource(R.string.m3g_current_language, selectedLanguage),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

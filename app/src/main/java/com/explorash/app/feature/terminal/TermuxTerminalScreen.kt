package com.explorash.app.feature.terminal

import android.app.PendingIntent
import com.explorash.app.R
import androidx.compose.ui.res.stringResource
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

private const val TERMUX_PACKAGE = "com.termux"
private const val TERMUX_RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
private const val TERMUX_RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"
private const val EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
private const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
private const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
private const val EXTRA_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT"

// Keys within Termux's callback bundle, matching TermuxConstants.
private const val EXTRA_RESULT_BUNDLE = "result"
private const val RESULT_STDOUT = "stdout"
private const val RESULT_STDERR = "stderr"
private const val RESULT_EXIT_CODE = "exitCode"
private const val RESULT_ERR = "err"
private const val RESULT_ERRMSG = "errmsg"
private const val MAX_DISPLAY_CHARS = 60_000
private const val ACTION_EXPLORASH_TERMUX_RESULT = "com.explorash.app.TERMUX_RESULT"
private const val EXTRA_CAPTURE_RESULT = "capture_result"

private val requestIds = AtomicInteger(1000)

private enum class TermuxProblem { APP_MISSING, RUN_COMMAND_PERMISSION, ALLOW_EXTERNAL_APPS, GENERIC }

/** Only the current request/result lives in memory: no command history or persistent session. */
private data class TermuxUiState(
    val stdout: String = "",
    val stderr: String = "",
    val exitCode: Int? = null,
    val error: String? = null,
    val apiErrorCode: Int? = null,
    val problem: TermuxProblem? = null,
    val running: Boolean = false,
)

private object TermuxResultStore {
    private val _state = MutableStateFlow(TermuxUiState())
    val state = _state.asStateFlow()

    fun beginOneShot() { _state.value = TermuxUiState(running = true) }

    fun fail(problem: TermuxProblem, message: String? = null) {
        _state.value = TermuxUiState(problem = problem, error = message)
    }

    fun receive(bundle: Bundle?) {
        if (bundle == null) {
            fail(TermuxProblem.GENERIC)
            return
        }
        val stdout = bundle.getString(RESULT_STDOUT).orEmpty().takeLast(MAX_DISPLAY_CHARS)
        val stderr = bundle.getString(RESULT_STDERR).orEmpty().takeLast(MAX_DISPLAY_CHARS)
        val errCode = bundle.getInt(RESULT_ERR, 0)
        val errMessage = bundle.getString(RESULT_ERRMSG)
        val problem = when {
            errCode == -1 -> TermuxProblem.ALLOW_EXTERNAL_APPS
            !errMessage.isNullOrBlank() || errCode != 0 -> TermuxProblem.GENERIC
            else -> null
        }
        _state.value = TermuxUiState(
            stdout = stdout,
            stderr = stderr,
            exitCode = bundle.getInt(RESULT_EXIT_CODE, Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE },
            error = errMessage,
            apiErrorCode = errCode.takeIf { it != 0 },
            problem = problem,
        )
    }
}

/** Private manifest receiver; invoked by the explicit PendingIntent created for this command. */
class TermuxResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!intent.getBooleanExtra(EXTRA_CAPTURE_RESULT, true)) return
        TermuxResultStore.receive(intent.getBundleExtra(EXTRA_RESULT_BUNDLE))
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun TermuxTerminalScreen(modifier: Modifier = Modifier, active: Boolean = true) {
    val context = LocalContext.current
    val result by TermuxResultStore.state.collectAsState()
    val apiErrorText = result.apiErrorCode?.let { stringResource(R.string.m3a_api_error, it) }
    val apiErrorGuidance = if (result.apiErrorCode == -1) stringResource(R.string.m3a_api_error_guidance) else null
    val errorDetails = listOfNotNull(result.error, apiErrorText, apiErrorGuidance)
        .joinToString("\n")
        .ifBlank { null }
    var command by remember { mutableStateOf("") }
    var dialogProblem by remember { mutableStateOf<TermuxProblem?>(null) }
    var pendingCommand by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val queuedCommand = pendingCommand
        pendingCommand = null
        if (granted && !queuedCommand.isNullOrBlank()) {
            val issue = dispatchOneShotToTermux(context, queuedCommand)
            if (issue != null) dialogProblem = issue
        } else if (!granted) {
            TermuxResultStore.fail(TermuxProblem.RUN_COMMAND_PERMISSION)
            dialogProblem = TermuxProblem.RUN_COMMAND_PERMISSION
        }
    }

    fun launchCommand(rawCommand: String) {
        if (rawCommand.isBlank()) return
        if (!isTermuxInstalled(context)) {
            TermuxResultStore.fail(TermuxProblem.APP_MISSING)
            dialogProblem = TermuxProblem.APP_MISSING
            return
        }
        if (context.checkSelfPermission(TERMUX_RUN_COMMAND_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            pendingCommand = rawCommand.trim()
            permissionLauncher.launch(TERMUX_RUN_COMMAND_PERMISSION)
            return
        }
        val issue = dispatchOneShotToTermux(context, rawCommand)
        if (issue != null) dialogProblem = issue
    }

    var wasActive by remember { mutableStateOf(active) }
    LaunchedEffect(active) {
        if (active) {
            // Keep lock acquisition and smoke test in one stateless shell invocation.
            launchCommand("termux-wake-lock; ls /sdcard")
        } else {
            pendingCommand = null
            if (wasActive && isTermuxInstalled(context) &&
                context.checkSelfPermission(TERMUX_RUN_COMMAND_PERMISSION) == PackageManager.PERMISSION_GRANTED
            ) {
                // Cleanup is silent and must not replace the visible result or trigger its dialog.
                dispatchOneShotToTermux(context, "termux-wake-unlock", captureResult = false)
            }
        }
        wasActive = active
    }

    LaunchedEffect(result.problem) {
        result.problem?.let { dialogProblem = it }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text("Termux") }) },
    ) { innerPadding ->
      Column(
        modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text("${stringResource(R.string.m3a_termux_title)}", style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold)
        Text(
            "${stringResource(R.string.m3a_termux_desc)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = command,
            onValueChange = { command = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("${stringResource(R.string.m3a_command)}") },
            placeholder = { Text("${stringResource(R.string.m3a_command_hint)}") },
            textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 14.sp),
            minLines = 2,
            maxLines = 5,
            shape = RoundedCornerShape(16.dp),
        )

        Button(
            onClick = {
                launchCommand(command)
                // Clear the submitted line; if permission is needed the command is queued in memory.
                command = ""
            },
            enabled = command.isNotBlank() && !result.running,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (result.running) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("${stringResource(R.string.m3a_waiting)}")
            } else {
                Text("${stringResource(R.string.m3a_run)}")
            }
        }

        Text("${stringResource(R.string.m3a_output)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            SelectionContainer {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (result.running) Text("${stringResource(R.string.m3a_running)}",
                        fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                    if (result.stdout.isNotEmpty()) {
                        Text("STDOUT", color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(result.stdout, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                    }
                    if (result.stderr.isNotEmpty()) {
                        Text("STDERR", color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(result.stderr, fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.error)
                    }
                    result.exitCode?.let {
                        HorizontalDivider()
                        Text(stringResource(R.string.m3a_exit_code, it), fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!result.running && result.stdout.isBlank() && result.stderr.isBlank() && errorDetails == null) {
                        Text("${stringResource(R.string.m3a_output_hint)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                    }
                    errorDetails?.let {
                        Text(it, color = MaterialTheme.colorScheme.error,
                            fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                }
            }
        }
      }
    }

    dialogProblem?.let { issue ->
        TermuxSetupDialog(
            problem = issue,
            details = errorDetails,
            onDismiss = { dialogProblem = null },
            onOpenSettings = {
                val settingsIntent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                )
                runCatching { context.startActivity(settingsIntent) }
            },
            onOpenUrl = { url ->
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            },
        )
    }
}

/** Returns an immediate setup error, or null after dispatching one finite command request. */
private fun dispatchOneShotToTermux(
    context: Context,
    rawCommand: String,
    captureResult: Boolean = true,
): TermuxProblem? {
    val command = rawCommand.trim()
    if (command.isEmpty()) return null

    if (!isTermuxInstalled(context)) return TermuxProblem.APP_MISSING

    if (context.checkSelfPermission(TERMUX_RUN_COMMAND_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
        return TermuxProblem.RUN_COMMAND_PERMISSION
    }

    val requestId = requestIds.incrementAndGet()
    val callback = Intent(context, TermuxResultReceiver::class.java)
        .setAction(ACTION_EXPLORASH_TERMUX_RESULT)
        .putExtra("request_id", requestId)
        .putExtra(EXTRA_CAPTURE_RESULT, captureResult)
    val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
    val callbackPendingIntent = PendingIntent.getBroadcast(
        context,
        requestId,
        callback,
        PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag,
    )

    val intent = Intent(ACTION_RUN_COMMAND).apply {
        // Official Termux RUN_COMMAND is received by this one-shot service endpoint.
        setClassName(TERMUX_PACKAGE, TERMUX_RUN_COMMAND_SERVICE)
        putExtra(EXTRA_COMMAND_PATH, "/data/data/com.termux/files/usr/bin/sh")
        // One shell invocation. `cd x && ls` works; a separate later `cd x` does not persist.
        putExtra(EXTRA_ARGUMENTS, arrayOf("-c", command))
        putExtra(EXTRA_WORKDIR, "~/")
        // Termux's app-shell/background mode returns stdout and stderr as separate result fields.
        putExtra(EXTRA_BACKGROUND, true)
        putExtra(EXTRA_PENDING_INTENT, callbackPendingIntent)
    }

    return try {
        if (captureResult) TermuxResultStore.beginOneShot()
        context.startService(intent)
        null
    } catch (_: SecurityException) {
        if (captureResult) TermuxResultStore.fail(TermuxProblem.RUN_COMMAND_PERMISSION)
        TermuxProblem.RUN_COMMAND_PERMISSION
    } catch (e: Exception) {
        if (captureResult) TermuxResultStore.fail(TermuxProblem.GENERIC, e.localizedMessage)
        TermuxProblem.GENERIC
    }
}

private fun isTermuxInstalled(context: Context): Boolean = try {
        context.packageManager.getApplicationInfo(TERMUX_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

@Composable
private fun TermuxSetupDialog(
    problem: TermuxProblem,
    details: String?,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val title = when (problem) {
        TermuxProblem.APP_MISSING -> "${stringResource(R.string.m3a_missing_title)}"
        TermuxProblem.RUN_COMMAND_PERMISSION -> "${stringResource(R.string.m3a_permission_title)}"
        TermuxProblem.ALLOW_EXTERNAL_APPS -> "${stringResource(R.string.m3a_allow_title)}"
        TermuxProblem.GENERIC -> "${stringResource(R.string.m3a_generic_title)}"
    }
    val explanation = when (problem) {
        TermuxProblem.APP_MISSING -> "${stringResource(R.string.m3a_missing_expl)}"
        TermuxProblem.RUN_COMMAND_PERMISSION -> "${stringResource(R.string.m3a_permission_expl)}"
        TermuxProblem.ALLOW_EXTERNAL_APPS -> "${stringResource(R.string.m3a_allow_expl)}"
        TermuxProblem.GENERIC -> details ?: "${stringResource(R.string.m3a_generic_expl)}"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(explanation)
                if (!details.isNullOrBlank() && problem != TermuxProblem.GENERIC) {
                    Text(details, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            when (problem) {
                TermuxProblem.RUN_COMMAND_PERMISSION -> TextButton(onClick = {
                    onDismiss()
                    onOpenSettings()
                }) { Text("${stringResource(R.string.m3a_settings)}") }
                TermuxProblem.APP_MISSING -> TextButton(onClick = {
                    onOpenUrl("https://f-droid.org/packages/com.termux/")
                }) { Text("${stringResource(R.string.m3a_fdroid)}") }
                else -> TextButton(onClick = onDismiss) { Text("${stringResource(R.string.m3a_close)}") }
            }
        },
        dismissButton = if (problem == TermuxProblem.APP_MISSING) {
            {
                Row {
                    TextButton(onClick = { onOpenUrl("https://github.com/termux/termux-app/releases") }) {
                        Text("${stringResource(R.string.m3a_github)}")
                    }
                    TextButton(onClick = onDismiss) { Text("${stringResource(R.string.m3a_close)}") }
                }
            }
        } else null,
    )
}

package com.explorash.app.feature.privileged

import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Explicit Root backend powered by libsu; it is used only when the user opts into this backend. */
class RootPrivilegedFileManager : ShellPrivilegedFileManager() {
    override suspend fun currentAvailability(): BackendAvailability = withContext(Dispatchers.IO) {
        try {
            val result = Shell.getShell()
            val available = result.isRoot
            BackendAvailability(available, available, if (available) "Root UID" else "App UID (Root unavailable)", if (available) null else "Root access is unavailable or was denied")
        } catch (e: Exception) {
            BackendAvailability(false, false, "App UID (Root unavailable)", e.message ?: "Unable to start Root shell")
        }
    }

    override suspend fun execute(command: String, stdin: ByteArray?): CommandResult = withContext(Dispatchers.IO) {
        val shell = Shell.getShell()
        check(shell.isRoot) { "Root access is unavailable or was denied" }
        val stdout = mutableListOf<String>()
        val stderr = mutableListOf<String>()
        val actual = if (stdin == null) command else {
            // Data is transported as base64 (not raw shell input); execute the already-quoted target command in a subshell.
            val encoded = android.util.Base64.encodeToString(stdin, android.util.Base64.NO_WRAP)
            "printf %s ${shellQuote(encoded)} | base64 -d | sh -c ${shellQuote(command)}"
        }
        val result = Shell.cmd(actual).to(stdout, stderr).exec()
        CommandResult(result.code, stdout.joinToString("\n").toByteArray(), stderr.joinToString("\n").toByteArray())
    }
}

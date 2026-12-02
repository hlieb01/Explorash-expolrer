package com.explorash.app.feature.privileged

import android.util.Base64
import java.io.ByteArrayOutputStream

/** Runs in Shizuku's shell/root UserService process; no Android app Context is assumed. */
class ShizukuShellUserService : IShizukuShell.Stub() {
    override fun execute(command: String, stdin: ByteArray): Array<String> {
        val process = ProcessBuilder("sh", "-c", command).start()
        val stdout = ByteArrayOutputStream()
        val stderr = ByteArrayOutputStream()
        val outThread = Thread { process.inputStream.use { it.copyTo(stdout) } }.apply { start() }
        val errThread = Thread { process.errorStream.use { it.copyTo(stderr) } }.apply { start() }
        process.outputStream.use { stream -> if (stdin.isNotEmpty()) stream.write(stdin) }
        val exitCode = process.waitFor()
        outThread.join()
        errThread.join()
        return arrayOf(
            exitCode.toString(),
            Base64.encodeToString(stdout.toByteArray(), Base64.NO_WRAP),
            Base64.encodeToString(stderr.toByteArray(), Base64.NO_WRAP),
        )
    }
}

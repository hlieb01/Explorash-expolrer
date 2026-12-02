package com.explorash.app.feature.privileged

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku

/** Uses Shizuku's shell process identity, which is not root and does not imply access to scoped storage areas. */
class ShizukuPrivilegedFileManager(context: Context) : ShellPrivilegedFileManager() {
    private val appContext = context.applicationContext

    override suspend fun currentAvailability(): BackendAvailability {
        val running = try { Shizuku.pingBinder() } catch (_: Exception) { false }
        val granted = running && try { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED } catch (_: Exception) { false }
        return BackendAvailability(running && granted, granted, "Shizuku shell (not root)", when {
            !running -> "Shizuku service is unavailable"
            !granted -> "Shizuku permission has not been granted"
            else -> null
        })
    }

    /** Explicitly request the Shizuku runtime permission; call from a UI action, never automatically. */
    fun requestPermission(requestCode: Int) {
        if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(requestCode)
        }
    }

    override suspend fun execute(command: String, stdin: ByteArray?): CommandResult = withContext(Dispatchers.IO) {
        val state = currentAvailability()
        check(state.available) { state.detail ?: "Shizuku permission denied" }
        val connected = CompletableDeferred<IShizukuShell>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (binder == null || !binder.pingBinder()) connected.completeExceptionally(IllegalStateException("Shizuku UserService connection failed"))
                else connected.complete(IShizukuShell.Stub.asInterface(binder))
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                if (!connected.isCompleted) connected.completeExceptionally(IllegalStateException("Shizuku UserService disconnected"))
            }
        }
        val args = Shizuku.UserServiceArgs(ComponentName(appContext, ShizukuShellUserService::class.java))
            .tag("explorash-file-shell").version(1).daemon(false)
        var bound = false
        try {
            Shizuku.bindUserService(args, connection)
            bound = true
            val service = withTimeout(20_000) { connected.await() }
            val fields = service.execute(command, stdin ?: ByteArray(0))
            check(fields.size >= 3) { "Invalid response from Shizuku UserService" }
            CommandResult(fields[0].toInt(), Base64.decode(fields[1], Base64.DEFAULT), Base64.decode(fields[2], Base64.DEFAULT))
        } finally {
            if (bound) runCatching { Shizuku.unbindUserService(args, connection, true) }
        }
    }
}

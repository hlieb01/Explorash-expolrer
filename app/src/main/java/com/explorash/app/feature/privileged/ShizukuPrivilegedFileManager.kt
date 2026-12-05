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

/** Uses Shizuku's independent shell/ADB UID; it never requests or depends on Root access. */
class ShizukuPrivilegedFileManager(context: Context) : ShellPrivilegedFileManager() {
    private val appContext = context.applicationContext
    private val stateLock = Any()
    private var connection: ServiceConnection? = null
    private var serviceReady: CompletableDeferred<IShizukuShell>? = null
    private var cachedService: IShizukuShell? = null
    private var closed = false

    private fun userServiceArgs() = Shizuku.UserServiceArgs(
        ComponentName(appContext, ShizukuShellUserService::class.java),
    ).tag("explorash-file-shell").version(1).daemon(false)

    private fun invalidate(target: ServiceConnection, cause: Throwable) {
        val shouldUnbind = synchronized(stateLock) {
            if (connection !== target) false else {
                connection = null
                cachedService = null
                serviceReady?.takeIf { !it.isCompleted }?.completeExceptionally(cause)
                serviceReady = null
                true
            }
        }
        if (shouldUnbind) {
            runCatching { Shizuku.unbindUserService(userServiceArgs(), target, true) }
        }
    }

    /** Release the long-lived Shizuku binding when this manager is explicitly shut down. */
    suspend fun close() {
        val old = synchronized(stateLock) {
            closed = true
            val binding = connection
            connection = null
            cachedService = null
            serviceReady?.takeIf { !it.isCompleted }
                ?.completeExceptionally(IllegalStateException("Shizuku manager is closed"))
            serviceReady = null
            binding
        }
        if (old != null) {
            runCatching { Shizuku.unbindUserService(userServiceArgs(), old, true) }
        }
    }

    private suspend fun connectedService(): IShizukuShell {
        val deadConnection = synchronized(stateLock) {
            if (cachedService != null && cachedService?.asBinder()?.pingBinder() != true) connection else null
        }
        deadConnection?.let {
            invalidate(it, IllegalStateException("Shizuku UserService binder is no longer alive"))
        }

        val ready = synchronized(stateLock) {
            check(!closed) { "Shizuku manager is closed" }
            cachedService?.let { service ->
                if (service.asBinder().pingBinder()) return service
            }
            serviceReady?.let { return@synchronized it }

            val pending = CompletableDeferred<IShizukuShell>()
            val candidate = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    if (binder == null || !binder.pingBinder()) {
                        invalidate(this, IllegalStateException("Shizuku UserService connection failed"))
                        return
                    }
                    try {
                        val shell = IShizukuShell.Stub.asInterface(binder)
                        binder.linkToDeath({ invalidate(this, IllegalStateException("Shizuku UserService binder died")) }, 0)
                        val accepted = synchronized(stateLock) {
                            if (connection === this && !closed) {
                                cachedService = shell
                                true
                            } else false
                        }
                        if (accepted) pending.complete(shell)
                        else runCatching { Shizuku.unbindUserService(userServiceArgs(), this, true) }
                    } catch (error: Throwable) {
                        invalidate(this, error)
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    invalidate(this, IllegalStateException("Shizuku UserService disconnected"))
                }

                override fun onBindingDied(name: ComponentName?) {
                    invalidate(this, IllegalStateException("Shizuku UserService binding died"))
                }

                override fun onNullBinding(name: ComponentName?) {
                    invalidate(this, IllegalStateException("Shizuku UserService returned a null binding"))
                }
            }
            connection = candidate
            serviceReady = pending
            try {
                Shizuku.bindUserService(userServiceArgs(), candidate)
            } catch (error: Throwable) {
                invalidate(candidate, error)
                pending.completeExceptionally(error)
            }
            pending
        }
        return try {
            withTimeout(20_000) { ready.await() }
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.TimeoutCancellationException) {
                val stale = synchronized(stateLock) {
                    if (serviceReady === ready) connection else null
                }
                stale?.let { invalidate(it, IllegalStateException("Shizuku UserService connection timed out", error)) }
            }
            throw error
        }
    }

    override suspend fun currentAvailability(): BackendAvailability {
        val running = try { Shizuku.pingBinder() } catch (_: Exception) { false }
        val granted = running && try { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED } catch (_: Exception) { false }
        return BackendAvailability(running && granted, granted, "Shizuku shell UID (ADB; not Root)", when {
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
        val service = connectedService()
        val fields = withTimeout(20_000) { service.execute(command, stdin ?: ByteArray(0)) }
        check(fields.size >= 3) { "Invalid response from Shizuku UserService" }
        CommandResult(fields[0].toInt(), Base64.decode(fields[1], Base64.DEFAULT), Base64.decode(fields[2], Base64.DEFAULT))
    }
}

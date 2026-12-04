package com.explorash.app.feature.privileged

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A privileged backend. Results include denials and ordinary command failures; callers need not catch them. */
interface PrivilegedFileManager {
    suspend fun availability(): BackendAvailability
    suspend fun list(path: String): FileOperationResult<List<String>>
    suspend fun exists(path: String): FileOperationResult<Boolean>
    suspend fun isDirectory(path: String): FileOperationResult<Boolean>
    suspend fun isSymbolicLink(path: String): FileOperationResult<Boolean>
    suspend fun read(path: String): FileOperationResult<ByteArray>
    suspend fun write(path: String, bytes: ByteArray): FileOperationResult<Unit>
    suspend fun copy(source: String, destination: String): FileOperationResult<Unit>
    suspend fun move(source: String, destination: String): FileOperationResult<Unit>
    suspend fun delete(path: String, recursive: Boolean = false): FileOperationResult<Unit>
    suspend fun createDirectory(path: String, recursive: Boolean = true): FileOperationResult<Unit>
    suspend fun createEmptyFile(path: String): FileOperationResult<Unit>
}

enum class BackendKind { SHIZUKU, ROOT }

/** Actual process privilege, not a promise that every path is accessible. SUP_SYS_APP is reserved for future use. */
enum class PrivilegeLevel { STANDARD, APP, SHIZUKU_SHELL, ROOT, SUP_SYS_APP }

data class BackendAvailability(val available: Boolean, val permissionGranted: Boolean, val identity: String, val detail: String? = null)
sealed interface FileOperationResult<out T> {
    data class Success<T>(val value: T) : FileOperationResult<T>
    data class Failure(val message: String, val exitCode: Int? = null) : FileOperationResult<Nothing>
}

data class CommandResult(val exitCode: Int, val stdout: ByteArray, val stderr: ByteArray) {
    fun text(): String = stdout.toString(Charsets.UTF_8)
    fun errorText(): String = stderr.toString(Charsets.UTF_8)
}

/** Shell-safe POSIX single-quote escaping. Never interpolate a raw caller path into a command. */
internal fun shellQuote(value: String): String {
    require(value.isNotEmpty()) { "Path must not be empty" }
    require('\u0000' !in value) { "Path must not contain NUL" }
    return "'" + value.replace("'", "'\\''") + "'"
}

/** Prevent catastrophic removal of filesystem/system roots, including paths with trailing slashes. */
internal fun validateDeletablePath(path: String) {
    require(path.isNotBlank() && '\u0000' !in path) { "Invalid path" }
    val normalized = path.trimEnd('/').ifEmpty { "/" }
    val protected = setOf("/", "/system", "/vendor", "/product", "/system_ext", "/odm", "/apex", "/proc", "/sys", "/dev", "/metadata", "/data", "/storage", "/mnt")
    require(normalized !in protected) { "Refusing to delete protected system root: $normalized" }
}

abstract class ShellPrivilegedFileManager : PrivilegedFileManager {
    protected abstract suspend fun execute(command: String, stdin: ByteArray? = null): CommandResult
    protected abstract suspend fun currentAvailability(): BackendAvailability
    override suspend fun availability() = withContext(Dispatchers.IO) { currentAvailability() }

    private suspend fun run(command: String, stdin: ByteArray? = null): FileOperationResult<CommandResult> = withContext(Dispatchers.IO) {
        try {
            val result = execute(command, stdin)
            if (result.exitCode == 0) FileOperationResult.Success(result)
            else FileOperationResult.Failure(result.errorText().ifBlank { "Command failed (${result.exitCode})" }, result.exitCode)
        } catch (e: Exception) { FileOperationResult.Failure(e.message ?: e.javaClass.simpleName) }
    }
    private fun q(path: String) = shellQuote(path)
    override suspend fun list(path: String): FileOperationResult<List<String>> = when (val r = run("ls -A -- ${q(path)}")) {
        is FileOperationResult.Success -> FileOperationResult.Success(r.value.text().lineSequence().filter { it.isNotEmpty() }.toList())
        is FileOperationResult.Failure -> r
    }
    override suspend fun exists(path: String) = bool("[ -e ${q(path)} ] || [ -L ${q(path)} ]")
    override suspend fun isDirectory(path: String) = bool("[ -d ${q(path)} ]")
    override suspend fun isSymbolicLink(path: String) = bool("[ -L ${q(path)} ]")
    private suspend fun bool(command: String): FileOperationResult<Boolean> = withContext(Dispatchers.IO) {
        try { FileOperationResult.Success(execute(command).exitCode == 0) }
        catch (e: Exception) { FileOperationResult.Failure(e.message ?: e.javaClass.simpleName) }
    }
    override suspend fun read(path: String): FileOperationResult<ByteArray> = when (val r = run("base64 ${q(path)}")) {
        is FileOperationResult.Success -> try {
            FileOperationResult.Success(android.util.Base64.decode(r.value.text().filterNot(Char::isWhitespace), android.util.Base64.DEFAULT))
        } catch (e: Exception) { FileOperationResult.Failure(e.message ?: "Invalid base64 file data") }
        is FileOperationResult.Failure -> r
    }
    override suspend fun write(path: String, bytes: ByteArray) = when (val r = run("cat > ${q(path)}", bytes)) {
        is FileOperationResult.Success -> FileOperationResult.Success(Unit)
        is FileOperationResult.Failure -> r
    }
    override suspend fun copy(source: String, destination: String) = unit("cp -- ${q(source)} ${q(destination)}")
    override suspend fun move(source: String, destination: String) = unit("mv -- ${q(source)} ${q(destination)}")
    override suspend fun delete(path: String, recursive: Boolean): FileOperationResult<Unit> {
        return try { validateDeletablePath(path); unit("rm ${if (recursive) "-r" else ""}f -- ${q(path)}") }
        catch (e: Exception) { FileOperationResult.Failure(e.message ?: "Invalid delete path") }
    }
    override suspend fun createDirectory(path: String, recursive: Boolean) = unit("mkdir ${if (recursive) "-p" else ""} -- ${q(path)}")
    override suspend fun createEmptyFile(path: String): FileOperationResult<Unit> = when (val alreadyThere = exists(path)) {
        is FileOperationResult.Success -> if (alreadyThere.value) FileOperationResult.Failure("Path already exists: $path") else unit("touch -- ${q(path)}")
        is FileOperationResult.Failure -> alreadyThere
    }
    private suspend fun unit(command: String): FileOperationResult<Unit> = when (val r = run(command)) {
        is FileOperationResult.Success -> FileOperationResult.Success(Unit)
        is FileOperationResult.Failure -> r
    }
}

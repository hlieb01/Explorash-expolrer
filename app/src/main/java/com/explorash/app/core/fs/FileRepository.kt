package com.explorash.app.core.fs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.explorash.app.feature.privileged.FileOperationResult
import com.explorash.app.feature.privileged.PrivilegedFileManager
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.charset.StandardCharsets

/** Direct shared-storage operations. Callers must gate these APIs with MANAGE_EXTERNAL_STORAGE. */
class FileRepository(private val privilegedFileManager: PrivilegedFileManager? = null) {
    private val privilegedDirectories = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val privilegedSymlinks = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    suspend fun listFiles(directory: File): List<File> = withContext(Dispatchers.IO) {
        try {
            requireAccessibleDirectory(directory)
            val children = directory.listFiles() ?: throw IOException("Не удалось прочитать каталог: ${directory.path}")
            children.sortedWith(FILE_ORDER)
        } catch (error: Exception) {
            val manager = availableManager() ?: throw error
            val names = requireSuccess(manager.list(directory.absolutePath))
            val children = names.map { File(directory, it) }
            children.forEach { child ->
                if (requireSuccess(manager.isSymbolicLink(child.absolutePath))) privilegedSymlinks += child.absolutePath
                else if (requireSuccess(manager.isDirectory(child.absolutePath))) privilegedDirectories += child.absolutePath
            }
            children.sortedWith(Comparator { left, right ->
                when {
                    isDirectory(left) && !isDirectory(right) -> -1
                    !isDirectory(left) && isDirectory(right) -> 1
                    else -> left.name.compareTo(right.name, ignoreCase = true)
                }
            })
        }
    }

    fun isDirectory(file: File): Boolean = file.absolutePath in privilegedDirectories ||
        (file.isDirectory && !isSymbolicLink(file))

    fun isSymbolicLink(file: File): Boolean = file.absolutePath in privilegedSymlinks || Files.isSymbolicLink(file.toPath())

    suspend fun copy(source: File, destination: File): File = withContext(Dispatchers.IO) {
        try {
            requireSource(source)
            requireNewDestination(destination)
            ensureDestinationParent(destination)
            rejectSymlink(source)
            rejectCopyIntoSelf(source, destination)
            copyTreeSafely(source, destination)
        } catch (error: Exception) {
            val manager = availableManager() ?: throw error
            verifyPrivilegedSourceAndDestination(manager, source, destination)
            requireSuccess(manager.copy(source.absolutePath, destination.absolutePath))
        }
        destination
    }

    suspend fun move(source: File, destination: File): File = withContext(Dispatchers.IO) {
        try {
            requireSource(source)
            requireNewDestination(destination)
            ensureDestinationParent(destination)
            rejectSymlink(source)
            rejectCopyIntoSelf(source, destination)
            if (source.renameTo(destination)) return@withContext destination
            copyTreeSafely(source, destination)
            try { deleteTree(source) } catch (error: IOException) {
                runCatching { deleteTree(destination) }
                throw IOException("Копіювання завершилося, але вихідний файл не вдалося видалити", error)
            }
        } catch (error: Exception) {
            val manager = availableManager() ?: throw error
            verifyPrivilegedSourceAndDestination(manager, source, destination)
            requireSuccess(manager.move(source.absolutePath, destination.absolutePath))
        }
        destination
    }

    suspend fun delete(target: File) = withContext(Dispatchers.IO) {
        try {
            if (!target.exists() && !Files.isSymbolicLink(target.toPath())) throw IOException("Файл не знайдено: ${target.path}")
            deleteTree(target)
        } catch (error: Exception) {
            val manager = availableManager() ?: throw error
            requireSuccess(manager.delete(target.absolutePath, recursive = true))
        }
    }

    suspend fun createDirectory(directory: File): File = withContext(Dispatchers.IO) {
        try {
            if (directory.exists()) {
                if (directory.isDirectory) return@withContext directory
                throw IOException("По цьому шляху вже існує файл: ${directory.path}")
            }
            ensureDestinationParent(directory)
            if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Не вдалося створити каталог: ${directory.path}")
        } catch (error: Exception) {
            val manager = availableManager() ?: throw error
            if (requireSuccess(manager.exists(directory.absolutePath))) {
                if (requireSuccess(manager.isDirectory(directory.absolutePath))) return@withContext directory
                throw IOException("Path already exists: ${directory.path}")
            }
            requireSuccess(manager.createDirectory(directory.absolutePath, recursive = false))
        }
        directory
    }

    suspend fun createFile(file: File): File = withContext(Dispatchers.IO) {
        try {
            requireNewDestination(file)
            ensureDestinationParent(file)
            if (!file.createNewFile()) throw IOException("Не вдалося створити файл: ${file.path}")
        } catch (error: Exception) {
            val manager = availableManager() ?: throw error
            if (requireSuccess(manager.exists(file.absolutePath))) throw IOException("Path already exists: ${file.path}")
            requireSuccess(manager.createEmptyFile(file.absolutePath))
        }
        file
    }

    suspend fun readText(file: File): String = withContext(Dispatchers.IO) {
        val bytes = readBytes(file)
        if (bytes.size > MAX_TEXT_BYTES) throw IOException("Text file is larger than the 8 MiB editor limit")
        String(bytes, StandardCharsets.UTF_8)
    }

    suspend fun writeText(file: File, text: String) = writeBytes(file, text.toByteArray(StandardCharsets.UTF_8))

    suspend fun readBytes(file: File): ByteArray = withContext(Dispatchers.IO) {
        try {
            rejectSymlink(file)
            if (!file.isFile || !file.canRead()) throw IOException("File is not readable: ${file.path}")
            if (file.length() > MAX_PRIVILEGED_READ_BYTES) throw IOException("File is too large to open in Explorash")
            file.readBytes()
        } catch (error: Exception) {
            val manager = availableManager() ?: throw error
            if (requireSuccess(manager.isSymbolicLink(file.absolutePath))) throw IOException("Symbolic link reading is blocked")
            if (!requireSuccess(manager.exists(file.absolutePath))) throw IOException("File does not exist: ${file.path}")
            val bytes = requireSuccess(manager.read(file.absolutePath))
            if (bytes.size > MAX_PRIVILEGED_READ_BYTES) throw IOException("File is too large to open in Explorash")
            bytes
        }
    }

    suspend fun writeBytes(file: File, bytes: ByteArray) = withContext(Dispatchers.IO) {
        try {
            rejectSymlink(file)
            if (!file.isFile || !file.canWrite()) throw IOException("File is not writable: ${file.path}")
            file.writeBytes(bytes)
        } catch (error: Exception) {
            val manager = availableManager() ?: throw error
            if (requireSuccess(manager.isSymbolicLink(file.absolutePath))) throw IOException("Symbolic link writing is blocked")
            if (!requireSuccess(manager.exists(file.absolutePath))) throw IOException("File does not exist: ${file.path}")
            requireSuccess(manager.write(file.absolutePath, bytes))
        }
    }

    /** Streams ordinarily accessible media; privileged reads are size-capped before writing to cache. */
    suspend fun materializeForPlayback(file: File, destination: File): File = withContext(Dispatchers.IO) {
        if (file.isFile && file.canRead() && !Files.isSymbolicLink(file.toPath())) {
            destination.parentFile?.mkdirs()
            FileInputStream(file).buffered().use { input -> FileOutputStream(destination, false).buffered().use(input::copyTo) }
        } else {
            val bytes = readBytes(file)
            if (bytes.size > MAX_PRIVILEGED_READ_BYTES) throw IOException("Privileged media file is too large for safe caching")
            destination.parentFile?.mkdirs()
            destination.writeBytes(bytes)
        }
        destination
    }

    private suspend fun availableManager(): PrivilegedFileManager? = try {
        privilegedFileManager?.takeIf { it.availability().available }
    } catch (_: Exception) { null }

    private suspend fun verifyPrivilegedSourceAndDestination(manager: PrivilegedFileManager, source: File, destination: File) {
        if (!requireSuccess(manager.exists(source.absolutePath))) throw IOException("Source does not exist: ${source.path}")
        if (requireSuccess(manager.isSymbolicLink(source.absolutePath))) throw IOException("Symbolic links are not allowed: ${source.path}")
        if (requireSuccess(manager.exists(destination.absolutePath))) throw IOException("Destination already exists: ${destination.path}")
        if (!requireSuccess(manager.isDirectory(destination.absoluteFile.parentFile?.absolutePath ?: ""))) {
            throw IOException("Destination parent is not a directory")
        }
    }

    private fun <T> requireSuccess(result: FileOperationResult<T>): T = when (result) {
        is FileOperationResult.Success -> result.value
        is FileOperationResult.Failure -> throw IOException(result.message)
    }

    private fun requireAccessibleDirectory(directory: File) {
        if (!directory.exists()) throw IOException("Каталог не найден: ${directory.path}")
        if (!directory.isDirectory) throw IOException("Это не каталог: ${directory.path}")
        if (!directory.canRead()) throw IOException("Нет доступа на чтение: ${directory.path}")
    }

    private fun requireSource(source: File) {
        if (!source.exists() && !Files.isSymbolicLink(source.toPath())) {
            throw IOException("Исходный файл не найден: ${source.path}")
        }
        if (!source.canRead()) throw IOException("Нет доступа на чтение: ${source.path}")
    }

    private fun requireNewDestination(destination: File) {
        if (destination.exists() || Files.isSymbolicLink(destination.toPath())) {
            throw IOException("Назначение уже существует: ${destination.path}")
        }
    }

    private fun ensureDestinationParent(destination: File) {
        val parent = destination.absoluteFile.parentFile
            ?: throw IOException("У назначения отсутствует родительский каталог")
        if (!parent.isDirectory || !parent.canWrite()) {
            throw IOException("Нет доступа на запись в каталог: ${parent.path}")
        }
    }

    private fun rejectSymlink(file: File) {
        if (Files.isSymbolicLink(file.toPath())) {
            throw IOException("Операция с символическими ссылками запрещена: ${file.path}")
        }
    }

    private fun rejectCopyIntoSelf(source: File, destination: File) {
        if (!source.isDirectory) return
        val sourcePath = source.canonicalFile.toPath()
        val destinationPath = destination.canonicalFile.toPath()
        if (destinationPath.startsWith(sourcePath)) {
            throw IOException("Нельзя поместить каталог внутрь самого себя")
        }
    }

    private fun copyTreeSafely(source: File, destination: File) {
        try {
            copyTree(source, destination)
        } catch (error: Exception) {
            if (destination.exists() || Files.isSymbolicLink(destination.toPath())) {
                runCatching { deleteTree(destination) }
            }
            throw error
        }
    }

    private fun copyTree(source: File, destination: File) {
        rejectSymlink(source)
        if (source.isDirectory) {
            if (!destination.mkdir()) throw IOException("Не удалось создать: ${destination.path}")
            val children = source.listFiles()
                ?: throw IOException("Не удалось прочитать каталог: ${source.path}")
            children.forEach { child -> copyTree(child, File(destination, child.name)) }
        } else {
            val parent = destination.parentFile
            if (parent != null && !parent.isDirectory && !parent.mkdirs()) {
                throw IOException("Не удалось создать каталог: ${parent.path}")
            }
            FileInputStream(source).buffered().use { input ->
                FileOutputStream(destination, false).buffered().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun deleteTree(target: File) {
        // Do not follow links: delete the link itself, not its target.
        if (!Files.isSymbolicLink(target.toPath()) && target.isDirectory) {
            val children = target.listFiles()
                ?: throw IOException("Не удалось прочитать каталог: ${target.path}")
            children.forEach(::deleteTree)
        }
        if (!target.delete()) throw IOException("Не удалось удалить: ${target.path}")
    }

    private companion object {
        const val MAX_TEXT_BYTES = 8 * 1024 * 1024
        const val MAX_PRIVILEGED_READ_BYTES = 96 * 1024 * 1024
        fun isRealDirectory(file: File): Boolean = file.isDirectory && !Files.isSymbolicLink(file.toPath())

        val FILE_ORDER = Comparator<File> { left, right ->
            when {
                isRealDirectory(left) && !isRealDirectory(right) -> -1
                !isRealDirectory(left) && isRealDirectory(right) -> 1
                else -> left.name.compareTo(right.name, ignoreCase = true)
                    .takeIf { it != 0 } ?: left.name.compareTo(right.name)
            }
        }
    }
}

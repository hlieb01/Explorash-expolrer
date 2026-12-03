package com.explorash.app.feature.archive

import com.github.junrar.Archive
import net.lingala.zip4j.ZipFile as Zip4jFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.util.Locale

class ArchiveRepository {
    fun list(archive: File): List<ArchiveEntry> {
        require(archive.isFile && archive.canRead()) { "Archive is not readable: ${archive.path}" }
        return when (archive.extension.lowercase(Locale.ROOT)) {
            "zip" -> Zip4jFile(archive).fileHeaders.map { header ->
                ArchiveEntry(header.fileName, header.uncompressedSize, header.isDirectory)
            }
            "rar" -> Archive(archive).use { rar ->
                rar.fileHeaders.map { header ->
                    ArchiveEntry(header.fileName ?: "(unnamed entry)", header.fullUnpackSize, header.isDirectory)
                }
            }
            else -> throw IOException("Only ZIP and RAR archives are supported")
        }.sortedWith(compareBy<ArchiveEntry> { !it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    /** Extracts regular file bytes only. Archive paths and existing symlinks are rejected. */
    fun extract(archive: File, destination: File): Int {
        require(archive.isFile && archive.canRead()) { "Archive is not readable: ${archive.path}" }
        val root = destination.canonicalFile
        if (!root.exists() && !root.mkdirs()) throw IOException("Cannot create destination: ${root.path}")
        if (!root.isDirectory) throw IOException("Destination is not a directory: ${root.path}")
        var extracted = 0
        var totalBytes = 0L

        fun writeEntry(name: String, directory: Boolean, declaredSize: Long, openStream: (() -> java.io.InputStream)?) {
            val entry = safeDestination(root, name, directory)
            if (directory) {
                if (!entry.exists() && !entry.mkdirs()) throw IOException("Cannot create directory: ${entry.path}")
                return
            }
            if (declaredSize < 0 || declaredSize > MAX_ENTRY_BYTES) throw IOException("Archive entry exceeds the 512 MiB per-file safety limit")
            if (entry.exists()) throw IOException("Refusing to overwrite existing file: ${entry.path}")
            if (!entry.createNewFile()) throw IOException("Cannot create file: ${entry.path}")
            try {
                openStream!!.invoke().use { input ->
                    FileOutputStream(entry, false).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var entryBytes = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            entryBytes += count
                            totalBytes += count
                            if (entryBytes > MAX_ENTRY_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                                throw IOException("Archive exceeds the extraction safety limit")
                            }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                extracted++
            } catch (error: Exception) {
                entry.delete()
                throw error
            }
        }

        when (archive.extension.lowercase(Locale.ROOT)) {
            "zip" -> {
                val zip = Zip4jFile(archive)
                zip.fileHeaders.forEach { header ->
                    writeEntry(header.fileName, header.isDirectory, header.uncompressedSize) {
                        zip.getInputStream(header)
                    }
                }
            }
            "rar" -> Archive(archive).use { rar ->
                rar.fileHeaders.forEach { header ->
                    val name = header.fileName ?: throw IOException("Archive contains an unnamed entry")
                    writeEntry(name, header.isDirectory, header.fullUnpackSize) {
                        rar.getInputStream(header)
                    }
                }
            }
            else -> throw IOException("Only ZIP and RAR archives are supported")
        }
        return extracted
    }

    private fun safeDestination(root: File, rawName: String, directory: Boolean): File {
        val normalized = rawName.replace('\\', '/')
        if (normalized.isBlank() || normalized.startsWith('/') || normalized.startsWith("//") ||
            Regex("^[A-Za-z]:").containsMatchIn(normalized) || normalized.contains('\u0000')) {
            throw IOException("Unsafe archive path: $rawName")
        }
        val parts = normalized.split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty() || parts.any { it == "." || it == ".." }) throw IOException("Unsafe archive path: $rawName")

        var parent = root
        for (part in parts.dropLast(1)) {
            parent = File(parent, part)
            if (Files.isSymbolicLink(parent.toPath())) throw IOException("Archive path crosses a symbolic link: $rawName")
            if (parent.exists() && !parent.isDirectory) throw IOException("Archive path conflicts with a file: $rawName")
            if (!parent.exists() && !parent.mkdir()) throw IOException("Cannot create directory: ${parent.path}")
        }
        val target = File(parent, parts.last())
        if (Files.isSymbolicLink(target.toPath())) throw IOException("Refusing to write through a symbolic link: $rawName")
        val rootPath = root.canonicalFile.toPath()
        if (!target.canonicalFile.toPath().startsWith(rootPath)) throw IOException("Archive path escapes the destination: $rawName")
        if (directory && target.exists() && !target.isDirectory) throw IOException("Archive directory conflicts with a file: $rawName")
        return target
    }

    data class ArchiveEntry(val name: String, val sizeBytes: Long, val isDirectory: Boolean)

    private companion object {
        const val MAX_ENTRY_BYTES = 512L * 1024L * 1024L
        const val MAX_TOTAL_BYTES = 2L * 1024L * 1024L * 1024L
    }
}

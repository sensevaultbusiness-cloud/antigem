package ai.antigem.data.remote

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Atomic local file writes (spec Feature C §5.4 / Feature F): write to a
 * temp file in the target's directory, fsync it, optionally back up the
 * existing target, then atomically rename over the target.
 */
object AtomicFileWrite {

    /**
     * Atomically replace [path] with [content].
     * If [path] already exists, a backup copy is written to
     * `<path>.bak` before the rename.
     */
    fun atomicWriteWithBackup(path: File, content: ByteArray) {
        val dir = path.parentFile ?: File(".")
        val tmp = Files.createTempFile(dir.toPath(), "antigem-", ".tmp").toFile()
        tmp.outputStream().use { it.write(content) }
        // fsync the temp file before the rename.
        fsync(tmp.toPath())
        if (path.exists()) {
            val backup = File(dir, path.name + ".bak")
            Files.copy(path.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        moveAtomically(tmp, path)
    }

    /** Atomically replace [path] with [content] (no backup). */
    fun atomicWrite(path: File, content: ByteArray) {
        val dir = path.parentFile ?: File(".")
        val tmp = Files.createTempFile(dir.toPath(), "antigem-", ".tmp").toFile()
        tmp.outputStream().use { it.write(content) }
        fsync(tmp.toPath())
        moveAtomically(tmp, path)
    }

    private fun fsync(path: java.nio.file.Path) {
        val ch = java.nio.channels.FileChannel.open(path)
        try {
            ch.force(true)
        } finally {
            ch.close()
        }
    }

    private fun moveAtomically(from: File, to: File) {
        try {
            java.nio.file.Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
            java.nio.file.Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

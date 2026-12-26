package ai.antigem.data.engineering.project

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest

/**
 * Stages user-selected content into the worker-readable Linux workspace (spec §5.3.1, §50.2): a `content://` URI is
 * never a POSIX path, so every import streams through an injected [ContentSource] into an ordinary file under the
 * AntiGem-managed workspace, computing the SHA-256 while copying, promoting atomically (staged temp + rename), and
 * leaving the user's original untouched. ZIP sources are validated by [ArchiveSafetyValidator] **before** any entry is
 * extracted, extracted into an isolated staging directory and promoted only when every entry landed; a failure cleans
 * only staging, never a previously promoted import.
 */
interface ContentSource {
    /** Opens the content for reading; the caller owns closing. Throwing reports an unreadable/revoked source. */
    fun open(): InputStream
    /** The best display name when the provider gives none; empty for "unknown". */
    val displayName: String get() = ""
    val sizeBytes: Long get() = -1
}

/** One committed import: the real filesystem path handed to the worker, plus its verified identity. */
data class ImportManifest(
    val importedPath: String,
    val sha256: String,
    val bytes: Long,
    val importedAt: Long
)

/** Why an import was refused or failed — actionable, never a raw provider exception text. Throwable on purpose:
 *  it rides the [Result] failure channel, and callers match it with `is` (never by message string). */
sealed class ImportError(why: String) : RuntimeException(why) {
    data class UnreadableSource(val why: String) : ImportError(why)
    data class UnsafeArchive(val why: String, val entry: String) : ImportError("$why (entry: $entry)")
    data class DestinationExists(val path: String) : ImportError("an import already exists at $path; pass overwrite only through an explicit user decision")
    data class Io(val why: String) : ImportError(why)
}

class WorkspaceImportManager(private val workspaceRoot: File) {

    /** Streams [source] into `destDir/<name>` as an immutable staged copy (spec snapshot rule §5.3): tmp + fsync + rename. */
    fun importFile(source: ContentSource, destDir: File, name: String): Result<ImportManifest> = runCatching {
        destDir.mkdirs()
        require(isWithinRoot(destDir)) { "import destination must stay inside the workspace" }
        val safeName = name.replace('/', '_').replace('\\', '_').take(120).ifBlank { "import" }
        val target = File(destDir, safeName)
        val digest = MessageDigest.getInstance("SHA-256")
        var bytes = 0L
        val tmp = File(destDir, ".$safeName.staging")
        try {
            source.open().use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        bytes += n
                    }
                    out.flush()
                    out.fd.sync()
                }
            }
            if (!tmp.renameTo(target)) {
                target.delete()
                if (!tmp.renameTo(target)) throw java.io.IOException("cannot promote staged file to $target")
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
        ImportManifest(target.absolutePath, digest.digest().joinToString("") { "%02x".format(it) }, bytes, System.currentTimeMillis())
    }

    /**
     * Streams a ZIP [source] into `destDir/<name>/` after [ArchiveSafetyValidator] approves every entry: validation
     * happens on the staged archive file first, extraction goes to an isolated `.staging-…` directory, and only a
     * fully extracted tree is promoted. [overwrite] must be true to replace an existing import (a checkpoint and an
     * explicit user decision per §15); the default refuses.
     */
    fun importZip(source: ContentSource, destDir: File, name: String,
                  limits: ArchiveSafetyValidator.Limits = ArchiveSafetyValidator.Limits(),
                  overwrite: Boolean = false): Result<ImportManifest> = runCatching {
        val archive = importFile(source, destDir, name + ".zip").getOrElse { throw it }
        try {
            extractZip(File(archive.importedPath), File(destDir, name), limits, overwrite)
            archive
        } finally {
            // the staged archive itself is scaffolding: keep the user's workspace clean, the tree is the artifact
            File(archive.importedPath).delete()
        }
    }

    private fun extractZip(archive: File, target: File, limits: ArchiveSafetyValidator.Limits, overwrite: Boolean) {
        if (target.exists() && !overwrite) throw ImportError.DestinationExists(target.absolutePath)
        java.util.zip.ZipFile(archive).use { zip ->
            when (val verdict = ArchiveSafetyValidator.validate(ArchiveSafetyValidator.zipEntries(zip), limits)) {
                is ArchiveSafetyValidator.Verdict.Unsafe -> throw ImportError.UnsafeArchive(verdict.why, verdict.entry)
                ArchiveSafetyValidator.Verdict.Ok -> Unit
            }
            val staging = File(target.parentFile, ".${target.name}.staging-${System.nanoTime()}")
            try {
                staging.mkdirs()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val ze = entries.nextElement()
                    if (ze.isDirectory) continue
                    val out = File(staging, ze.name)
                    // defense in depth: even a validator bug must not let an entry write outside staging
                    if (!out.canonicalPath.startsWith(staging.canonicalPath + File.separator)) {
                        throw ImportError.UnsafeArchive("entry resolves outside the staging root", ze.name)
                    }
                    out.parentFile?.mkdirs()
                    zip.getInputStream(ze).use { input ->
                        FileOutputStream(out).use { fs ->
                            input.copyTo(fs, 64 * 1024)
                            fs.fd.sync()
                        }
                    }
                }
                if (target.exists()) target.deleteRecursively()
                if (!staging.renameTo(target)) {
                    target.deleteRecursively()
                    if (!staging.renameTo(target)) throw java.io.IOException("cannot promote staged tree to $target")
                }
            } finally {
                if (staging.exists()) staging.deleteRecursively()
            }
        }
    }

    private fun isWithinRoot(dir: File): Boolean =
        dir.absolutePath.startsWith(workspaceRoot.absolutePath.trimEnd('/') + "/") || dir == workspaceRoot
}

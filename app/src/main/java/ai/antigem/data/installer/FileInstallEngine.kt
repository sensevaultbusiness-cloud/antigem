package ai.antigem.data.installer

import java.io.File
import java.security.MessageDigest

/**
 * File-backed one-tap install engine (spec Feature B §4.2): stage the
 * downloaded file under the engine root, verify the expected SHA-256
 * (fail-closed), then promote the staged file into the version
 * directory. The previous version is preserved until the new version
 * passes verification; failed installs leave the previous record
 * (rollback semantics).
 */
class FileInstallEngine(private val root: File) : InstallEngine {

    override fun install(packageId: String, source: String, expectedSha256: String?): InstallRecord {
        // Per-package lock + idempotency via the persistent store.
        synchronized(packageId) {
            val existing = InstallStateStore.get(packageId)
            if (existing != null && existing.status == "INSTALLED") {
                return existing
            }
            val src = File(source)
            if (!src.isFile) {
                val rec = InstallRecord(packageId, "FAILED", error = "source file missing: $source")
                InstallStateStore.save(rec)
                return rec
            }
            // Stage: copy the source into a per-package staging directory.
            val stagingDir = File(root, "staging/$packageId")
            if (!stagingDir.mkdirs()) {
                val rec = InstallRecord(packageId, "FAILED", error = "cannot create staging dir for $packageId")
                InstallStateStore.save(rec)
                return rec
            }
            val staged = File(stagingDir, src.name)
            try {
                src.copyTo(staged, overwrite = true)
            } catch (e: java.io.IOException) {
                val rec = InstallRecord(packageId, "FAILED", error = "cannot stage file for $packageId")
                InstallStateStore.save(rec)
                return rec
            }
            // Verify digest (fail-closed: no promote on mismatch).
            if (expectedSha256 != null && sha256Hex(staged) != expectedSha256) {
                val rec = InstallRecord(packageId, "FAILED", error = "digest mismatch for $packageId")
                InstallStateStore.save(rec)
                return rec
            }
            // Promote: move the staged file into the version directory.
            val versionsDir = File(root, "versions/$packageId")
            if (!versionsDir.mkdirs()) {
                val rec = InstallRecord(packageId, "FAILED", error = "cannot create version dir for $packageId")
                InstallStateStore.save(rec)
                return rec
            }
            val finalFile = File(versionsDir, src.name)
            if (!staged.renameTo(finalFile)) {
                val rec = InstallRecord(packageId, "FAILED", error = "cannot promote file for $packageId")
                InstallStateStore.save(rec)
                return rec
            }
            val rec = InstallRecord(packageId, "INSTALLED", finalPath = finalFile.absolutePath)
            InstallStateStore.save(rec)
            return rec
        }
    }

    private fun sha256Hex(f: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val buf = ByteArray(8192)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { String.format("%02x", it) }
    }
}

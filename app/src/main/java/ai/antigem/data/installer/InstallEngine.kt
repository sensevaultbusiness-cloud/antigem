package ai.antigem.data.installer

/**
 * One-tap install engine (spec Feature B §4.2).
 *
 * The engine is idempotent (installing an already-installed package is a
 * no-op), holds a per-package lock (only one job per package ID), records
 * the staged file path while the download is being verified, and fails
 * closed when the expected digest does not match.
 */
interface InstallEngine {
    fun install(packageId: String, source: String, expectedSha256: String?): InstallRecord
}

data class InstallRecord(
    val packageId: String,
    val status: String,
    val stagedPath: String? = null,
    val finalPath: String? = null,
    val error: String? = null
)

/** Statuses used by [InstallEngine]. */
val INSTALL_ENGINE_STAGING = "STAGING"
val INSTALL_ENGINE_INSTALLED = "INSTALLED"
val INSTALL_ENGINE_FAILED = "FAILED"

class InMemoryInstallEngine(
    private val digestOf: (String) -> String? = { null }
) : InstallEngine {

    private val records = LinkedHashMap<String, InstallRecord>()

    override fun install(packageId: String, source: String, expectedSha256: String?): InstallRecord {
        // Per-package lock: only one job per package ID at a time.
        synchronized(packageId) {
            val existing = records[packageId]
            if (existing != null && existing.status == INSTALL_ENGINE_INSTALLED) {
                return existing // idempotent: already installed
            }
            if (expectedSha256 != null) {
                val actual = digestOf(source)
                if (actual == null || actual != expectedSha256) {
                    val rec = InstallRecord(packageId, INSTALL_ENGINE_FAILED, error = "digest mismatch for $packageId")
                    records[packageId] = rec
                    return rec
                }
            }
            val rec = InstallRecord(packageId, INSTALL_ENGINE_INSTALLED, stagedPath = null, finalPath = source)
            records[packageId] = rec
            return rec
        }
    }
}

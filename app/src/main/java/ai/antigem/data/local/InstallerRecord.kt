package ai.antigem.data.local

/**
 * Persistent installer state record (spec Feature B.1).
 *
 * Captures every field the spec requires: package ID, source URL, version, runtime, arch,
 * install dir, executable path, digest, status, health-check/error/log refs, config IDs,
 * auth metadata and auto-start/disable.
 */
data class InstallerRecord(
    val packageId: String,
    val sourceUrl: String,
    val version: String,
    val runtime: String,
    val arch: String,
    val installDir: String,
    val executablePath: String,
    val digest: String? = null,
    val status: String,
    val healthCheckRef: String? = null,
    val errorRef: String? = null,
    val logRef: String? = null,
    val configIds: List<String> = emptyList(),
    val authMetadata: String? = null,
    val autoStart: Boolean = false
)

object InstallerRecordStore {
    private val records = LinkedHashMap<String, InstallerRecord>()

    fun save(record: InstallerRecord) {
        records[record.packageId] = record
    }

    fun get(packageId: String): InstallerRecord? = records[packageId]

    fun all(): List<InstallerRecord> = records.values.toList()

    fun updateStatus(packageId: String, status: String) {
        val r = records[packageId] ?: return
        records[packageId] = r.copy(status = status)
    }
}

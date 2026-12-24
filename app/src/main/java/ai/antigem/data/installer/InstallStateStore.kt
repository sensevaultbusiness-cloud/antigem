package ai.antigem.data.installer

/**
 * Persistent installer manifest/state store (spec Feature B §4.1).
 *
 * Install records are keyed by package ID; snapshot/restore is the
 * recovery path (app kill/reopen). Records live in memory here;
 * persistence wiring is provided by the host environment.
 */
object InstallStateStore {

    private val records = LinkedHashMap<String, InstallRecord>()

    /** Save (upsert) an install record keyed by package ID. */
    fun save(record: InstallRecord) {
        records[record.packageId] = record
    }

    /** Look up an install record by package ID (null when absent). */
    fun get(packageId: String): InstallRecord? = records[packageId]

    /** All records in insertion order. */
    fun all(): List<InstallRecord> = records.values.toList()

    /** Remove the record for a package ID. */
    fun remove(packageId: String) {
        records.remove(packageId)
    }

    /** Snapshot all records keyed by package ID (recovery path). */
    fun snapshot(): Map<String, InstallRecord> {
        val out = HashMap<String, InstallRecord>()
        for (r in records.values) out[r.packageId] = r
        return out
    }

    /** Clear all records (test hook). */
    fun clear() {
        records.clear()
    }

    /** Restore a snapshot (replaces current records). */
    fun restore(snapshot: Map<String, InstallRecord>) {
        records.clear()
        for (r in snapshot.values) records[r.packageId] = r
    }
}

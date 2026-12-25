package ai.antigem.data.installer

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Installer manifest/state store (spec Feature B §4.1).
 *
 * Install records are keyed by package ID; snapshot/restore is the in-process recovery
 * path (app kill/reopen). When [attach]ed, every mutation persists to the file as JSON,
 * so records survive app restarts — the one-tap installer's durable manifest.
 */
object InstallStateStore {

    @Serializable
    private data class InstallRecordPersisted(
        val packageId: String,
        val status: String,
        val stagedPath: String? = null,
        val finalPath: String? = null,
        val error: String? = null
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val records = LinkedHashMap<String, InstallRecord>()
    private var store: File? = null

    /** Attaches the JSON file records persist to, loading what it holds. */
    fun attach(file: File) {
        store = file
        records.clear()
        runCatching {
            if (file.exists()) {
                json.decodeFromString(ListSerializer(InstallRecordPersisted.serializer()), file.readText()).forEach { p ->
                    records[p.packageId] = InstallRecord(p.packageId, p.status, p.stagedPath, p.finalPath, p.error)
                }
            }
        }
    }

    /** The file the store persists to, when attached. */
    fun attachedFile(): File? = store

    /** Detaches the persistence file and clears the records (tests). */
    fun detach() {
        store = null
        records.clear()
    }

    /** Save (upsert) an install record keyed by package ID. */
    fun save(record: InstallRecord) {
        records[record.packageId] = record
        persist()
    }

    /** Look up an install record by package ID (null when absent). */
    fun get(packageId: String): InstallRecord? = records[packageId]

    /** All records in insertion order. */
    fun all(): List<InstallRecord> = records.values.toList()

    /** Remove the record for a package ID. */
    fun remove(packageId: String) {
        records.remove(packageId)
        persist()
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
        persist()
    }

    /** Restore a snapshot (replaces current records). */
    fun restore(snapshot: Map<String, InstallRecord>) {
        records.clear()
        for (r in snapshot.values) records[r.packageId] = r
        persist()
    }

    private fun persist() {
        val f = store ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val list = records.values.map { r -> InstallRecordPersisted(r.packageId, r.status, r.stagedPath, r.finalPath, r.error) }
            f.writeText(json.encodeToString(ListSerializer(InstallRecordPersisted.serializer()), list))
        }
    }
}

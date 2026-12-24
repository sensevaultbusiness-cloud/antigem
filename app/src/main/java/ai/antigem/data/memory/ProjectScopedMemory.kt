package ai.antigem.data.memory

/**
 * Project-scoped memory records (spec Feature E: extend AgentMemory, scoped to a project and agent).
 *
 * Records are deduplicated by [key]; history is kept in the record's [updatedAt]. No credentials are stored here.
 */
data class ProjectMemoryRecord(
    val key: String,
    val projectPath: String,
    val category: String,
    val content: String,
    val timestamp: String,
    val sourceFilePath: String? = null,
    val verified: Boolean = false
)

object ProjectScopedMemory {
    private val records = LinkedHashMap<String, ProjectMemoryRecord>() // key -> record

    /** Add a record; deduplicates by key (existing record is kept, updatedAt refreshed). */
    fun record(projectPath: String, key: String, category: String, content: String, sourceFilePath: String? = null): ProjectMemoryRecord? {
        val r = ProjectMemoryRecord(
            key = key,
            projectPath = projectPath,
            category = category,
            content = content,
            sourceFilePath = sourceFilePath,
            timestamp = java.time.Instant.now().toString()
        )
        val prev = records[key]
        if (prev != null) {
            val updated = prev.copy(timestamp = r.timestamp)
            records[key] = updated
            return updated
        }
        records[key] = r
        return r
    }

    /** All records for a project, in insertion order. */
    fun get(projectPath: String): List<ProjectMemoryRecord> = records.values.filter { it.projectPath == projectPath }

    /** Forget a project's memory (explicit user action). */
    fun forget(projectPath: String) {
        val it = records.entries.iterator()
        while (it.hasNext()) {
            if (it.next().value.projectPath == projectPath) it.remove()
        }
    }

    /** Snapshot all records keyed by record key (for recovery). */
    fun snapshot(): Map<String, ProjectMemoryRecord> {
        val out = HashMap<String, ProjectMemoryRecord>()
        for (r in records.values) {
            out[r.key] = r
        }
        return out
    }

    /** Restore a snapshot (recovery path). */
    fun restore(snapshot: Map<String, ProjectMemoryRecord>) {
        records.clear()
        for (r in snapshot.values) {
            records[r.key] = r
        }
    }

    /** Export a project's records as a deterministic JSON-like string. */
    fun exportJson(projectPath: String): String {
        val rs = get(projectPath)
        val sb = StringBuilder("[\n")
        rs.forEachIndexed { i, r ->
            sb.append("  {\"key\": \"").append(r.key).append("\", \"category\": \"").append(r.category)
                .append("\", \"content\": \"").append(r.content).append("\", \"verified\": ").append(r.verified)
                .append("}")
            if (i < rs.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("]\n")
        return sb.toString()
    }
}

package ai.antigem.data.memory

/**
 * Memory Inspector (spec Feature E.2): inspect, export and delete/forget project memory.
 */
object ProjectMemoryInspector {

    /** Inspect records for a project. */
    fun inspect(projectPath: String): List<ProjectMemoryRecord> =
        ProjectScopedMemory.get(projectPath)

    /** Export a project's records to a JSON-like string. */
    fun export(projectPath: String): String = ProjectScopedMemory.exportJson(projectPath)

    /** Delete (forget) a project's memory via explicit user action. */
    fun delete(projectPath: String) {
        ProjectScopedMemory.forget(projectPath)
    }

    /** Forget a project's memory (alias of delete). */
    fun forget(projectPath: String) {
        ProjectScopedMemory.forget(projectPath)
    }
}

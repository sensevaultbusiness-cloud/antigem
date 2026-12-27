package ai.antigem.data.engineering.environment

/**
 * The pack registry: the declared packs plus the installed set (in-memory; a later slice persists it).
 * Remote-only packs are never auto-installed — they are honestly labeled REMOTE_ONLY.
 */
object CapabilityPackRegistry {

    val packs: List<CapabilityPack> = listOf(
        CapabilityPack(
            id = "postman", name = "Postman MCP",
            description = "Postman MCP (existing catalog entry)",
            layers = listOf("mcp"), versions = mapOf("postman" to "1.2.3"),
            network = listOf("online"), auth = listOf("none"), permissions = listOf("mcp")
        ),
        CapabilityPack(
            id = "k6", name = "k6",
            description = "k6 load test MCP",
            layers = listOf("mcp"), versions = mapOf("k6" to "1.0.0"),
            network = listOf("online"), auth = listOf("none"), permissions = listOf("mcp")
        ),
        CapabilityPack(
            id = "semgrep", name = "Semgrep",
            description = "remote-only security scan pack",
            host = "remote-only", layers = listOf("security")
        )
    )

    private val installed = linkedSetOf<String>()

    fun find(id: String): CapabilityPack? = packs.firstOrNull { it.id == id }

    fun all(): List<CapabilityPack> = packs

    /** Test hook: clear the installed set. */
    fun reset() { installed.clear() }

    fun isInstalled(id: String): Boolean = id in installed

    /** Install one pack: known + local only; remote-only is refused (labeled REMOTE_ONLY instead). */
    fun install(id: String): Result<CapabilityPack> {
        val pack = find(id) ?: return Result.failure(IllegalStateException("unknown pack $id"))
        if (pack.host != "local")
            return Result.failure(IllegalStateException("pack $id is remote-only; it is labeled REMOTE_ONLY, never auto-installed"))
        installed.add(id)
        return Result.success(pack)
    }

    /** Uninstall one pack (safe: only installed packs are removed). */
    fun uninstall(id: String): Boolean {
        val was = id in installed
        installed.remove(id)
        return was
    }
}

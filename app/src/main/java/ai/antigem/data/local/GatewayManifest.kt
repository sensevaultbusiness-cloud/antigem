package ai.antigem.data.local

/**
 * Versioned LiteLLM Advanced Gateway manifest and remote gateway alternative (spec Feature A.3).
 */
data class GatewayManifestEntry(
    val id: String,
    val version: String,
    val configPath: String,
    val remoteUrl: String? = null,
    val enabled: Boolean = true
)

val LOCAL_GATEWAY_MANIFEST_VERSION = "1"

val LOCAL_GATEWAY_MANIFEST: List<GatewayManifestEntry> = listOf(
    GatewayManifestEntry(id = "local-default", version = LOCAL_GATEWAY_MANIFEST_VERSION, configPath = "local/default.yaml"),
    GatewayManifestEntry(id = "local-ultra", version = LOCAL_GATEWAY_MANIFEST_VERSION, configPath = "local/ultra.yaml", remoteUrl = "https://gateway.example.com/ultra.yaml")
)

fun resolveGatewayEntry(id: String): GatewayManifestEntry? = LOCAL_GATEWAY_MANIFEST.firstOrNull { it.id == id }

/** Remote gateway alternative for an entry (same id, hosted remotely). */
fun remoteGatewayAlternative(id: String): GatewayManifestEntry? {
    val entry = resolveGatewayEntry(id) ?: return null
    return entry.copy(remoteUrl = "https://remote.example.com/" + entry.id + ".yaml")
}

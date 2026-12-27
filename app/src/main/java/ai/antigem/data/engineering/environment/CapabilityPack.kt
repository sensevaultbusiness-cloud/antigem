package ai.antigem.data.engineering.environment

import kotlinx.serialization.Serializable

/**
 * A capability pack manifest (spec P10: "Capability pack manifest contract (layers, deps, versions, arch/host,
 * auth, network, sizes, health, rollback, agent matrix)"). Packs are declared here; nothing is downloaded
 * by this slice (no Local LLM packs, no weights).
 */
@Serializable
data class CapabilityPack(
    val id: String,
    val name: String,
    val description: String = "",
    val layers: List<String> = emptyList(),
    val dependencies: List<String> = emptyList(),
    val versions: Map<String, String> = emptyMap(),
    /** host requirement: "local" or "remote-only". */
    val host: String = "local",
    val archSupport: List<String> = emptyList(),
    val auth: List<String> = emptyList(),
    val network: List<String> = emptyList(),
    val sizeBytes: Long = 0,
    val license: String = "MIT",
    val permissions: List<String> = emptyList(),
    val agentMatrix: Map<String, List<String>> = emptyMap()
)

/** Health of a pack; READY only when verified. */
@Serializable
data class PackHealth(
    val packId: String,
    val state: String,
    val verified: Boolean,
    val notes: List<String> = emptyList()
)

object PackStates {
    const val NOT_INSTALLED = "NOT_INSTALLED"
    const val READY = "READY"
    const val REMOTE_ONLY = "REMOTE_ONLY"
}

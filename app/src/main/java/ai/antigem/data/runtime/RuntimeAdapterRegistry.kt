package ai.antigem.data.runtime

/**
 * Runtime adapter registry (spec Feature G §6.2–§6.8).
 *
 * Derived from [RuntimeCatalog] (the single source of truth); each runtime
 * records its host scope, supported artifact formats, restrictions,
 * security requirements and verification requirements.
 */
data class RuntimeAdapterInfo(
    val id: String,
    val name: String,
    val hostScope: String,
    val artifactFormats: List<String>,
    val restrictions: List<String>,
    val securityRequirements: List<String>,
    val verificationRequirements: List<String>
)

val RUNTIME_ADAPTERS: List<RuntimeAdapterInfo> = RUNTIME_CATALOG.map { it.asAdapterInfo() }

/** All runtime adapters. */
val ALL_RUNTIME_ADAPTERS: List<RuntimeAdapterInfo> get() = RUNTIME_ADAPTERS

/** Runtime adapters for an artifact format. */
fun runtimeAdaptersFor(artifactFormat: String): List<RuntimeAdapterInfo> =
    RUNTIME_ADAPTERS.filter { it.artifactFormats.contains(artifactFormat) }

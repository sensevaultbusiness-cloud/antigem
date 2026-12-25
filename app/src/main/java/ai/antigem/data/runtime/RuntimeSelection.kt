package ai.antigem.data.runtime

/**
 * Runtime selection matrix (spec Feature G §6.9).
 *
 * Derived from [RuntimeCatalog] (the single source of truth); each entry lists
 * the artifact formats it can serve and the important restriction.
 */
data class RuntimeOption(
    val id: String,
    val name: String,
    val artifactFormats: List<String>,
    val restriction: String
)

/** Candidate runtimes for an artifact format. */
fun candidateRuntimesFor(artifactFormat: String): List<RuntimeOption> =
    RUNTIME_CATALOG.filter { it.selectionArtifactFormats.contains(artifactFormat) }.map { it.asRuntimeOption() }

val RUNTIME_SELECTION: List<RuntimeOption> = RUNTIME_CATALOG.map { it.asRuntimeOption() }

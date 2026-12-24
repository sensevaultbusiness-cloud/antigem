package ai.antigem.data.modelhub

/**
 * Canonical model metadata record (spec Feature G §5.1).
 *
 * Every field is nullable/unknown-capable; unknown is never inferred from a model name or a source's claim alone.
 */
data class CanonicalModel(
    val canonicalFamilyId: String,
    val sourceId: String,
    val sourceRepositoryId: String,
    val modelName: String,
    val publisher: String,
    val sourceFetchedAt: String,
    val sourceRevision: String? = null,
    val description: String? = null,
    val modelCardUrl: String? = null,
    val licenseId: String? = null,
    val licenseName: String? = null,
    val licenseUrl: String? = null,
    val licenseClass: LicenseClass = LicenseClass.UNKNOWN,
    val gated: Boolean = false,
    val authRequired: Boolean = false,
    val accessApprovalStatus: String? = null,
    val architectures: List<String> = emptyList(),
    val parameterCount: Int? = null,
    val activeParameterCount: Int? = null,
    val modalities: List<String> = emptyList(),
    val tasks: List<String> = emptyList(),
    val publishedContextLength: Int? = null,
    val publishedCapabilities: ModelCapabilities = ModelCapabilities(),
    val downloads: Int? = null,
    val likes: Int? = null,
    val lastModified: String? = null,
    val provenance: String? = null,
    val metadataConfidence: MetadataConfidence = MetadataConfidence.UNKNOWN
)

/** Values allowed for a published capability claim (yes / no / unknown / source_claim). */
data class ModelCapabilities(
    val toolCalling: String = "unknown",
    val structuredOutput: String = "unknown",
    val vision: String = "unknown",
    val audio: String = "unknown",
    val thinking: String = "unknown"
)

enum class LicenseClass { PERMISSIVE, CUSTOM_OPEN_WEIGHTS, RESTRICTED_NONCOMMERCIAL, RESEARCH_ONLY, GATED_ACCESS, UNKNOWN }

enum class MetadataConfidence { HIGH, MEDIUM, LOW, UNKNOWN }

/**
 * Artifact / variant record (spec Feature G §5.2).
 *
 * `urlProvider` is a source ID + file path; the download URL is resolved at download time.
 */
data class ArtifactVariant(
    val id: String,
    val repoId: String,
    val filePath: String,
    val fileFormat: String,
    val sizeBytes: Long,
    val revision: String? = null,
    val quantization: String? = null,
    val sha256: String? = null,
    val urlProvider: String = "",
    val required: Boolean = true,
    val sidecars: List<String> = emptyList(),
    val runtimeCompatibility: List<String> = emptyList(),
    val memoryEstimate: String? = null,
    val license: String? = null
)

/**
 * Model installation state machine (spec Feature G §5.3 and companion §4.2 state machine).
 */
enum class ModelInstallState {
    DISCOVERED, ACCESS_CHECK_REQUIRED, DOWNLOAD_READY, DOWNLOADING, DOWNLOADED,
    INTEGRITY_VERIFIED, RUNTIME_COMPATIBLE, HARDWARE_PREFLIGHT_PASSED, INSTALLED,
    LOADED, INFERENCE_TEST_PASSED, REMOVED,
    ACCESS_DENIED, DOWNLOAD_FAILED, INTEGRITY_FAILED, INSUFFICIENT_STORAGE,
    RUNTIME_UNAVAILABLE, HARDWARE_UNSUPPORTED, LOAD_FAILED, INFERENCE_FAILED,
    TOOL_TEST_FAILED
}

/** Allowed transitions for a model record. */
val MODEL_STATE_TRANSITIONS: Map<String, Set<String>> = mapOf(
    "DISCOVERED" to setOf("ACCESS_CHECK_REQUIRED", "DOWNLOAD_READY"),
    "ACCESS_CHECK_REQUIRED" to setOf("DOWNLOAD_READY", "ACCESS_DENIED"),
    "DOWNLOAD_READY" to setOf("DOWNLOADING", "REMOVED"),
    "DOWNLOADING" to setOf("DOWNLOADED", "DOWNLOAD_FAILED", "REMOVED"),
    "DOWNLOADED" to setOf("INTEGRITY_VERIFIED", "INTEGRITY_FAILED", "REMOVED"),
    "INTEGRITY_VERIFIED" to setOf("RUNTIME_COMPATIBLE", "INTEGRITY_FAILED", "REMOVED"),
    "RUNTIME_COMPATIBLE" to setOf("HARDWARE_PREFLIGHT_PASSED", "RUNTIME_UNAVAILABLE", "REMOVED"),
    "HARDWARE_PREFLIGHT_PASSED" to setOf("INSTALLED", "HARDWARE_UNSUPPORTED", "REMOVED"),
    "INSTALLED" to setOf("LOADED"),
    "LOADED" to setOf("INFERENCE_TEST_PASSED", "TOOL_TEST_FAILED", "REMOVED")
)

/** Advance a state via an event name; returns null when the transition is not allowed. */
fun advanceModelState(current: ModelInstallState, event: String): ModelInstallState? {
    val allowed = MODEL_STATE_TRANSITIONS[current.name] ?: return null
    val next = ModelInstallState.entries.firstOrNull { it.name == event } ?: return null
    return if (allowed.contains(next.name)) next else null
}

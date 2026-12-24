package ai.antigem.data.modelhub

/**
 * Persisted records for the modelhub tables (spec §13).
 * One data class per required table; columns map 1:1 to the record fields.
 */
data class ModelHubSourceRecord(
    val id: String,
    val sourceId: String,
    val name: String,
    val enabled: Boolean,
    val lastRefresh: String?,
    val createdAt: String,
    val updatedAt: String
)

data class ModelHubModelRecord(
    val id: String,
    val sourceId: String,
    val sourceRepositoryId: String,
    val modelName: String,
    val publisher: String,
    val sourceRevision: String?,
    val licenseClass: String,
    val gated: Boolean,
    val state: String,
    val cachedAt: String
)

data class ModelHubArtifactRecord(
    val id: String,
    val repoId: String,
    val filePath: String,
    val fileFormat: String,
    val sizeBytes: Long,
    val revision: String?,
    val sha256: String?,
    val urlProvider: String,
    val sidecars: List<String>,
    val runtimeCompatibility: List<String>,
    val memoryEstimate: String?,
    val license: String?,
    val required: Boolean
)

data class ModelHubDownloadTaskRecord(
    val id: String,
    val modelId: String,
    val filePath: String,
    val status: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val etag: String?,
    val sha256: String?,
    val url: String?,
    val destinationPath: String?,
    val revision: String?,
    val createdAt: String,
    val updatedAt: String
)

data class ModelHubInstallationRecord(
    val id: String,
    val modelId: String,
    val variantId: String,
    val hostId: String?,
    val storagePath: String?,
    val state: String,
    val installedAt: String?,
    val removedAt: String?
)

data class ModelHubRuntimeInstallRecord(
    val id: String,
    val runtimeId: String,
    val version: String?,
    val source: String?,
    val status: String,
    val installedAt: String?
)

data class ModelHubHostRecord(
    val id: String,
    val hostId: String,
    val kind: String,
    val label: String,
    val paired: Boolean,
    val lastSeen: String?
)

data class ModelHubRuntimeAssignmentRecord(
    val id: String,
    val modelId: String,
    val runtimeId: String
)

data class ModelHubCapabilityTestRecord(
    val id: String,
    val modelId: String,
    val testType: String,
    val prompt: String?,
    val result: String,
    val detail: String?,
    val durationMs: Long?,
    val createdAt: String
)

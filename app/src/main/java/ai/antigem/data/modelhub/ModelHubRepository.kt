package ai.antigem.data.modelhub

/**
 * Business logic for the modelhub records, built on [ModelHubStore].
 * Record mapping is 1:1 with the persisted tables (spec §13).
 */
class ModelHubRepository(private val store: ModelHubStore) {

    /** Upserts the canonical model record (keyed by sourceRepositoryId). */
    fun upsertModel(model: CanonicalModel) {
        store.saveModel(
            ModelHubModelRecord(
                id = model.sourceRepositoryId,
                sourceId = model.sourceId,
                sourceRepositoryId = model.sourceRepositoryId,
                modelName = model.modelName,
                publisher = model.publisher,
                sourceRevision = model.sourceRevision,
                licenseClass = model.licenseClass.name,
                gated = model.gated,
                state = ModelInstallState.DISCOVERED.name,
                cachedAt = now()
            )
        )
    }

    /**
     * Advances a model record through the state machine (spec §5.3).
     * Returns false (without changing state) for unknown models or illegal transitions.
     */
    fun advanceModelState(modelId: String, event: String): Boolean {
        val record = store.model(modelId) ?: return false
        val current = runCatching { ModelInstallState.valueOf(record.state) }.getOrNull()
            ?: return false
        if (event == "ACCESS_CHECK_REQUIRED" && !record.gated) return false
        val next = advanceModelState(current, event) ?: return false
        store.saveModel(record.copy(state = next.name))
        return true
    }

    fun resolveArtifact(repoId: String, filePath: String): ModelHubArtifactRecord? =
        store.resolveArtifact(repoId, filePath)

    fun addAssignment(modelId: String, runtimeId: String) {
        store.addAssignment(modelId, runtimeId)
    }

    fun assignment(modelId: String): ModelHubRuntimeAssignmentRecord? =
        store.assignment(modelId)

    fun recordCapabilityTest(record: ModelHubCapabilityTestRecord) {
        store.saveCapabilityTest(record)
    }

    fun installationForModel(modelId: String): ModelHubInstallationRecord? =
        store.installationForModel(modelId)

    private fun now(): String = java.time.OffsetDateTime.now().toString()
}

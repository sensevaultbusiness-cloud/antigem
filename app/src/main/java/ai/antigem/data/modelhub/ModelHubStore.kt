package ai.antigem.data.modelhub

/**
 * Persistence contract for the modelhub tables (spec §13).
 * Implementations must behave like a keyed store: save* upserts by id,
 * lookup* return the record with that id (or null), and list* return all records.
 */
interface ModelHubStore {
    fun sources(): List<ModelHubSourceRecord>
    fun saveSource(record: ModelHubSourceRecord)
    fun source(id: String): ModelHubSourceRecord?
    fun setSourceEnabled(id: String, enabled: Boolean)
    fun models(): List<ModelHubModelRecord>
    fun saveModel(record: ModelHubModelRecord)
    fun model(id: String): ModelHubModelRecord?
    fun artifacts(): List<ModelHubArtifactRecord>
    fun saveArtifact(record: ModelHubArtifactRecord)
    fun artifactsForRepo(repoId: String): List<ModelHubArtifactRecord>
    fun resolveArtifact(repoId: String, filePath: String): ModelHubArtifactRecord?
    fun downloadTasks(): List<ModelHubDownloadTaskRecord>
    fun saveDownloadTask(record: ModelHubDownloadTaskRecord)
    fun downloadTask(id: String): ModelHubDownloadTaskRecord?
    fun updateDownloadTask(id: String, patch: (ModelHubDownloadTaskRecord) -> ModelHubDownloadTaskRecord): ModelHubDownloadTaskRecord?
    fun installations(): List<ModelHubInstallationRecord>
    fun saveInstallation(record: ModelHubInstallationRecord)
    fun installation(id: String): ModelHubInstallationRecord?
    fun installationForModel(modelId: String): ModelHubInstallationRecord?
    fun removeInstallation(id: String)
    fun runtimeInstalls(): List<ModelHubRuntimeInstallRecord>
    fun saveRuntimeInstall(record: ModelHubRuntimeInstallRecord)
    fun runtimeInstall(id: String): ModelHubRuntimeInstallRecord?
    fun hosts(): List<ModelHubHostRecord>
    fun saveHost(record: ModelHubHostRecord)
    fun host(id: String): ModelHubHostRecord?
    fun assignments(): List<ModelHubRuntimeAssignmentRecord>
    fun addAssignment(modelId: String, runtimeId: String)
    fun assignment(modelId: String): ModelHubRuntimeAssignmentRecord?
    fun capabilityTests(): List<ModelHubCapabilityTestRecord>
    fun saveCapabilityTest(record: ModelHubCapabilityTestRecord)
    fun capabilityTestsFor(modelId: String): List<ModelHubCapabilityTestRecord>
}

/**
 * In-memory [ModelHubStore] used by unit tests and by the repository
 * when no database is attached.
 */
class InMemoryModelHubStore : ModelHubStore {

    private val sourceList = mutableListOf<ModelHubSourceRecord>()
    private val modelList = mutableListOf<ModelHubModelRecord>()
    private val artifactList = mutableListOf<ModelHubArtifactRecord>()
    private val downloadTaskList = mutableListOf<ModelHubDownloadTaskRecord>()
    private val installationList = mutableListOf<ModelHubInstallationRecord>()
    private val runtimeInstallList = mutableListOf<ModelHubRuntimeInstallRecord>()
    private val hostList = mutableListOf<ModelHubHostRecord>()
    private val assignmentList = mutableListOf<ModelHubRuntimeAssignmentRecord>()
    private val capabilityTestList = mutableListOf<ModelHubCapabilityTestRecord>()

    override fun sources(): List<ModelHubSourceRecord> = sourceList.toList()

    override fun saveSource(record: ModelHubSourceRecord) {
        val i = sourceList.indexOfFirst { it.id == record.id }
        if (i >= 0) sourceList[i] = record else sourceList.add(record)
    }

    override fun source(id: String): ModelHubSourceRecord? = sourceList.firstOrNull { it.id == id }

    override fun setSourceEnabled(id: String, enabled: Boolean) {
        val s = source(id) ?: return
        saveSource(s.copy(enabled = enabled))
    }

    override fun models(): List<ModelHubModelRecord> = modelList.toList()

    override fun saveModel(record: ModelHubModelRecord) {
        val i = modelList.indexOfFirst { it.id == record.id }
        if (i >= 0) modelList[i] = record else modelList.add(record)
    }

    override fun model(id: String): ModelHubModelRecord? = modelList.firstOrNull { it.id == id }

    override fun artifacts(): List<ModelHubArtifactRecord> = artifactList.toList()

    override fun saveArtifact(record: ModelHubArtifactRecord) {
        val i = artifactList.indexOfFirst { it.id == record.id }
        if (i >= 0) artifactList[i] = record else artifactList.add(record)
    }

    override fun artifactsForRepo(repoId: String): List<ModelHubArtifactRecord> =
        artifactList.filter { it.repoId == repoId }

    override fun resolveArtifact(repoId: String, filePath: String): ModelHubArtifactRecord? =
        artifactList.firstOrNull { it.repoId == repoId && it.filePath == filePath }

    override fun downloadTasks(): List<ModelHubDownloadTaskRecord> = downloadTaskList.toList()

    override fun saveDownloadTask(record: ModelHubDownloadTaskRecord) {
        val i = downloadTaskList.indexOfFirst { it.id == record.id }
        if (i >= 0) downloadTaskList[i] = record else downloadTaskList.add(record)
    }

    override fun downloadTask(id: String): ModelHubDownloadTaskRecord? =
        downloadTaskList.firstOrNull { it.id == id }

    override fun updateDownloadTask(id: String, patch: (ModelHubDownloadTaskRecord) -> ModelHubDownloadTaskRecord): ModelHubDownloadTaskRecord? {
        val i = downloadTaskList.indexOfFirst { it.id == id }
        if (i < 0) return null
        val updated = patch(downloadTaskList[i])
        downloadTaskList[i] = updated
        return updated
    }

    override fun installations(): List<ModelHubInstallationRecord> = installationList.toList()

    override fun saveInstallation(record: ModelHubInstallationRecord) {
        val i = installationList.indexOfFirst { it.id == record.id }
        if (i >= 0) installationList[i] = record else installationList.add(record)
    }

    override fun installation(id: String): ModelHubInstallationRecord? =
        installationList.firstOrNull { it.id == id }

    override fun installationForModel(modelId: String): ModelHubInstallationRecord? =
        installationList.firstOrNull { it.modelId == modelId }

    override fun removeInstallation(id: String) {
        installationList.removeAll { it.id == id }
    }

    override fun runtimeInstalls(): List<ModelHubRuntimeInstallRecord> = runtimeInstallList.toList()

    override fun saveRuntimeInstall(record: ModelHubRuntimeInstallRecord) {
        val i = runtimeInstallList.indexOfFirst { it.id == record.id }
        if (i >= 0) runtimeInstallList[i] = record else runtimeInstallList.add(record)
    }

    override fun runtimeInstall(id: String): ModelHubRuntimeInstallRecord? =
        runtimeInstallList.firstOrNull { it.id == id }

    override fun hosts(): List<ModelHubHostRecord> = hostList.toList()

    override fun saveHost(record: ModelHubHostRecord) {
        val i = hostList.indexOfFirst { it.id == record.id }
        if (i >= 0) hostList[i] = record else hostList.add(record)
    }

    override fun host(id: String): ModelHubHostRecord? = hostList.firstOrNull { it.id == id }

    override fun assignments(): List<ModelHubRuntimeAssignmentRecord> = assignmentList.toList()

    override fun addAssignment(modelId: String, runtimeId: String) {
        assignmentList.add(ModelHubRuntimeAssignmentRecord(id = "$modelId->$runtimeId", modelId = modelId, runtimeId = runtimeId))
    }

    override fun assignment(modelId: String): ModelHubRuntimeAssignmentRecord? =
        assignmentList.firstOrNull { it.modelId == modelId }

    override fun capabilityTests(): List<ModelHubCapabilityTestRecord> = capabilityTestList.toList()

    override fun saveCapabilityTest(record: ModelHubCapabilityTestRecord) {
        val i = capabilityTestList.indexOfFirst { it.id == record.id }
        if (i >= 0) capabilityTestList[i] = record else capabilityTestList.add(record)
    }

    override fun capabilityTestsFor(modelId: String): List<ModelHubCapabilityTestRecord> =
        capabilityTestList.filter { it.modelId == modelId }
}

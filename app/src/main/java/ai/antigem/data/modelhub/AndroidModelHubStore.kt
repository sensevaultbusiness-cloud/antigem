package ai.antigem.data.modelhub

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Android SQLite-backed [ModelHubStore] (spec §13 persistence).
 *
 * Uses the versioned schema from [MODEL_HUB_SCHEMA_V1] (created in
 * onCreate; onUpgrade applies the same statements for pre-1 installs).
 * All interface methods are implemented over real SQLite queries;
 * behaviour matches [InMemoryModelHubStore] (keyed upserts, lookup
 * by id, list queries, patch helpers).
 */
class AndroidModelHubStore(context: Context) :
    SQLiteOpenHelper(context, "modelhub.db", null, MODEL_HUB_DB_VERSION),
    ModelHubStore {

    private val db: SQLiteDatabase get() = writableDatabase

    override fun onCreate(database: SQLiteDatabase) {
        for (sql in MODEL_HUB_SCHEMA_V1) database.execSQL(sql)
    }

    override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < MODEL_HUB_DB_VERSION) {
            for (sql in MODEL_HUB_SCHEMA_V1) database.execSQL(sql)
        }
    }

    // ---- generic query plumbing ----

    private fun <T> select(sql: String, args: Array<Any?> = arrayOf(), mapper: (Cursor) -> T): List<T> {
        val out = mutableListOf<T>()
        val selArgs = args.map { it?.toString() }.toTypedArray()
        // rawQuery runs the full SQL statement with bound arguments; SQLiteDatabase.query
        // would build "SELECT <columns> FROM <sql>" and break every lookup
        db.rawQuery(sql, selArgs).use { cur ->
            while (cur.moveToNext()) out.add(mapper(cur))
        }
        return out
    }

    // ---- row mappers (column order is fixed per table) ----

    private fun sourceMapper(cur: Cursor): ModelHubSourceRecord = ModelHubSourceRecord(
        id = cur.getString(0) ?: "",
        sourceId = cur.getString(1) ?: "",
        name = cur.getString(2) ?: "",
        enabled = cur.getInt(3) != 0,
        lastRefresh = cur.getString(4),
        createdAt = cur.getString(5) ?: "",
        updatedAt = cur.getString(6) ?: ""
    )

    private fun modelMapper(cur: Cursor): ModelHubModelRecord = ModelHubModelRecord(
        id = cur.getString(0) ?: "",
        sourceId = cur.getString(2) ?: "",
        sourceRepositoryId = cur.getString(3) ?: "",
        modelName = cur.getString(4) ?: "",
        publisher = cur.getString(5) ?: "",
        sourceRevision = cur.getString(6),
        licenseClass = cur.getString(7) ?: "UNKNOWN",
        gated = cur.getInt(8) != 0,
        state = cur.getString(9) ?: "",
        cachedAt = cur.getString(10) ?: ""
    )

    private fun artifactMapper(cur: Cursor): ModelHubArtifactRecord = ModelHubArtifactRecord(
        id = cur.getString(0) ?: "",
        repoId = cur.getString(1) ?: "",
        filePath = cur.getString(2) ?: "",
        fileFormat = cur.getString(3),
        sizeBytes = cur.getLong(4),
        revision = cur.getString(5),
        sha256 = cur.getString(6),
        urlProvider = cur.getString(7) ?: "",
        sidecars = cur.getString(8)?.split(",")?.filter { it.isNotBlank() } ?: emptyList(),
        runtimeCompatibility = cur.getString(9)?.split(",")?.filter { it.isNotBlank() } ?: emptyList(),
        memoryEstimate = cur.getString(10),
        license = cur.getString(11),
        required = cur.getInt(12) != 0
    )

    private fun downloadTaskMapper(cur: Cursor): ModelHubDownloadTaskRecord = ModelHubDownloadTaskRecord(
        id = cur.getString(0) ?: "",
        modelId = cur.getString(1) ?: "",
        filePath = cur.getString(2) ?: "",
        status = cur.getString(3) ?: "",
        totalBytes = cur.getLong(4),
        downloadedBytes = cur.getLong(5),
        etag = cur.getString(6),
        sha256 = cur.getString(7),
        url = cur.getString(8),
        destinationPath = cur.getString(9),
        revision = cur.getString(10),
        createdAt = cur.getString(11) ?: "",
        updatedAt = cur.getString(12) ?: ""
    )

    private fun installationMapper(cur: Cursor): ModelHubInstallationRecord = ModelHubInstallationRecord(
        id = cur.getString(0) ?: "",
        modelId = cur.getString(1) ?: "",
        variantId = cur.getString(2),
        hostId = cur.getString(3),
        storagePath = cur.getString(4),
        state = cur.getString(5) ?: "",
        installedAt = cur.getString(6),
        removedAt = cur.getString(7)
    )

    private fun runtimeInstallMapper(cur: Cursor): ModelHubRuntimeInstallRecord = ModelHubRuntimeInstallRecord(
        id = cur.getString(0) ?: "",
        runtimeId = cur.getString(1) ?: "",
        version = cur.getString(2),
        source = cur.getString(3),
        status = cur.getString(4) ?: "",
        installedAt = cur.getString(5)
    )

    private fun hostMapper(cur: Cursor): ModelHubHostRecord = ModelHubHostRecord(
        id = cur.getString(0) ?: "",
        hostId = cur.getString(1) ?: "",
        kind = cur.getString(2) ?: "",
        label = cur.getString(3) ?: "",
        paired = cur.getInt(4) != 0,
        lastSeen = cur.getString(5)
    )

    private fun assignmentMapper(cur: Cursor): ModelHubRuntimeAssignmentRecord = ModelHubRuntimeAssignmentRecord(
        id = cur.getString(0) ?: "",
        modelId = cur.getString(1) ?: "",
        runtimeId = cur.getString(2) ?: ""
    )

    private fun capabilityTestMapper(cur: Cursor): ModelHubCapabilityTestRecord = ModelHubCapabilityTestRecord(
        id = cur.getString(0) ?: "",
        modelId = cur.getString(1) ?: "",
        testType = cur.getString(2) ?: "",
        prompt = cur.getString(3),
        result = cur.getString(4) ?: "",
        detail = cur.getString(5),
        durationMs = if (cur.isNull(6)) null else cur.getLong(6),
        createdAt = cur.getString(7) ?: ""
    )

    // ---- ModelHubStore: sources ----

    override fun sources(): List<ModelHubSourceRecord> =
        select("SELECT id, sourceId, name, enabled, lastRefresh, createdAt, updatedAt FROM model_sources") { sourceMapper(it) }

    override fun saveSource(record: ModelHubSourceRecord) {
        db.execSQL(
            "INSERT OR REPLACE INTO model_sources(id, sourceId, name, enabled, lastRefresh, createdAt, updatedAt) VALUES(?,?,?,?,?,?,?)",
            arrayOf<Any?>(record.id, record.sourceId, record.name, if (record.enabled) 1 else 0, record.lastRefresh, record.createdAt, record.updatedAt)
        )
    }

    override fun source(id: String): ModelHubSourceRecord? =
        select("SELECT id, sourceId, name, enabled, lastRefresh, createdAt, updatedAt FROM model_sources WHERE id = ?", arrayOf(id)) { sourceMapper(it) }.firstOrNull()

    override fun setSourceEnabled(id: String, enabled: Boolean) {
        if (source(id) == null) return
        db.execSQL("UPDATE model_sources SET enabled = ? WHERE id = ?", arrayOf<Any?>(if (enabled) 1 else 0, id))
    }

    // ---- ModelHubStore: models ----

    override fun models(): List<ModelHubModelRecord> =
        select("SELECT id, modelId, sourceId, sourceRepositoryId, modelName, publisher, sourceRevision, licenseClass, gated, state, cachedAt FROM model_metadata_cache") { modelMapper(it) }

    override fun saveModel(record: ModelHubModelRecord) {
        db.execSQL(
            "INSERT OR REPLACE INTO model_metadata_cache(id, modelId, sourceId, sourceRepositoryId, modelName, publisher, sourceRevision, licenseClass, gated, state, cachedAt) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(record.id, record.id, record.sourceId, record.sourceRepositoryId, record.modelName, record.publisher, record.sourceRevision, record.licenseClass, if (record.gated) 1 else 0, record.state, record.cachedAt)
        )
    }

    override fun model(id: String): ModelHubModelRecord? =
        select("SELECT id, modelId, sourceId, sourceRepositoryId, modelName, publisher, sourceRevision, licenseClass, gated, state, cachedAt FROM model_metadata_cache WHERE id = ?", arrayOf(id)) { modelMapper(it) }.firstOrNull()

    // ---- ModelHubStore: artifacts ----

    override fun artifacts(): List<ModelHubArtifactRecord> =
        select("SELECT id, repoId, filePath, fileFormat, sizeBytes, revision, sha256, urlProvider, sidecars, runtimeCompatibility, memoryEstimate, license, required FROM model_artifacts") { artifactMapper(it) }

    override fun saveArtifact(record: ModelHubArtifactRecord) {
        db.execSQL(
            "INSERT OR REPLACE INTO model_artifacts(id, repoId, filePath, fileFormat, sizeBytes, revision, sha256, urlProvider, sidecars, runtimeCompatibility, memoryEstimate, license, required) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(record.id, record.repoId, record.filePath, record.fileFormat, record.sizeBytes, record.revision, record.sha256, record.urlProvider, record.sidecars.joinToString(","), record.runtimeCompatibility.joinToString(","), record.memoryEstimate, record.license, if (record.required) 1 else 0)
        )
    }

    override fun artifactsForRepo(repoId: String): List<ModelHubArtifactRecord> =
        select("SELECT id, repoId, filePath, fileFormat, sizeBytes, revision, sha256, urlProvider, sidecars, runtimeCompatibility, memoryEstimate, license, required FROM model_artifacts WHERE repoId = ?", arrayOf(repoId)) { artifactMapper(it) }

    override fun resolveArtifact(repoId: String, filePath: String): ModelHubArtifactRecord? =
        select("SELECT id, repoId, filePath, fileFormat, sizeBytes, revision, sha256, urlProvider, sidecars, runtimeCompatibility, memoryEstimate, license, required FROM model_artifacts WHERE repoId = ? AND filePath = ?", arrayOf(repoId, filePath)) { artifactMapper(it) }.firstOrNull()

    // ---- ModelHubStore: download tasks ----

    override fun downloadTasks(): List<ModelHubDownloadTaskRecord> =
        select("SELECT id, modelId, filePath, status, totalBytes, downloadedBytes, etag, sha256, url, destinationPath, revision, createdAt, updatedAt FROM model_download_tasks") { downloadTaskMapper(it) }

    override fun saveDownloadTask(record: ModelHubDownloadTaskRecord) {
        db.execSQL(
            "INSERT OR REPLACE INTO model_download_tasks(id, modelId, filePath, status, totalBytes, downloadedBytes, etag, sha256, url, destinationPath, revision, createdAt, updatedAt) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(record.id, record.modelId, record.filePath, record.status, record.totalBytes, record.downloadedBytes, record.etag, record.sha256, record.url, record.destinationPath, record.revision, record.createdAt, record.updatedAt)
        )
    }

    override fun downloadTask(id: String): ModelHubDownloadTaskRecord? =
        select("SELECT id, modelId, filePath, status, totalBytes, downloadedBytes, etag, sha256, url, destinationPath, revision, createdAt, updatedAt FROM model_download_tasks WHERE id = ?", arrayOf(id)) { downloadTaskMapper(it) }.firstOrNull()

    override fun updateDownloadTask(id: String, patch: (ModelHubDownloadTaskRecord) -> ModelHubDownloadTaskRecord): ModelHubDownloadTaskRecord? {
        val cur = downloadTask(id) ?: return null
        val updated = patch(cur)
        saveDownloadTask(updated)
        return updated
    }

    // ---- ModelHubStore: installations ----

    override fun installations(): List<ModelHubInstallationRecord> =
        select("SELECT id, modelId, variantId, hostId, storagePath, state, installedAt, removedAt FROM model_installations") { installationMapper(it) }

    override fun saveInstallation(record: ModelHubInstallationRecord) {
        db.execSQL(
            "INSERT OR REPLACE INTO model_installations(id, modelId, variantId, hostId, storagePath, state, installedAt, removedAt) VALUES(?,?,?,?,?,?,?,?)",
            arrayOf(record.id, record.modelId, record.variantId, record.hostId, record.storagePath, record.state, record.installedAt, record.removedAt)
        )
    }

    override fun installation(id: String): ModelHubInstallationRecord? =
        select("SELECT id, modelId, variantId, hostId, storagePath, state, installedAt, removedAt FROM model_installations WHERE id = ?", arrayOf(id)) { installationMapper(it) }.firstOrNull()

    override fun installationForModel(modelId: String): ModelHubInstallationRecord? =
        select("SELECT id, modelId, variantId, hostId, storagePath, state, installedAt, removedAt FROM model_installations WHERE modelId = ?", arrayOf(modelId)) { installationMapper(it) }.firstOrNull()

    override fun removeInstallation(id: String) {
        db.execSQL("DELETE FROM model_installations WHERE id = ?", arrayOf(id))
    }

    // ---- ModelHubStore: runtime installs ----

    override fun runtimeInstalls(): List<ModelHubRuntimeInstallRecord> =
        select("SELECT id, runtimeId, version, source, status, installedAt FROM runtime_installations") { runtimeInstallMapper(it) }

    override fun saveRuntimeInstall(record: ModelHubRuntimeInstallRecord) {
        db.execSQL(
            "INSERT OR REPLACE INTO runtime_installations(id, runtimeId, version, source, status, installedAt) VALUES(?,?,?,?,?,?)",
            arrayOf(record.id, record.runtimeId, record.version, record.source, record.status, record.installedAt)
        )
    }

    override fun runtimeInstall(id: String): ModelHubRuntimeInstallRecord? =
        select("SELECT id, runtimeId, version, source, status, installedAt FROM runtime_installations WHERE id = ?", arrayOf(id)) { runtimeInstallMapper(it) }.firstOrNull()

    // ---- ModelHubStore: hosts ----

    override fun hosts(): List<ModelHubHostRecord> =
        select("SELECT id, hostId, kind, label, paired, lastSeen FROM model_hosts") { hostMapper(it) }

    override fun saveHost(record: ModelHubHostRecord) {
        db.execSQL(
            "INSERT OR REPLACE INTO model_hosts(id, hostId, kind, label, paired, lastSeen) VALUES(?,?,?,?,?,?)",
            arrayOf<Any?>(record.id, record.hostId, record.kind, record.label, if (record.paired) 1 else 0, record.lastSeen)
        )
    }

    override fun host(id: String): ModelHubHostRecord? =
        select("SELECT id, hostId, kind, label, paired, lastSeen FROM model_hosts WHERE id = ?", arrayOf(id)) { hostMapper(it) }.firstOrNull()

    // ---- ModelHubStore: runtime assignments ----

    override fun assignments(): List<ModelHubRuntimeAssignmentRecord> =
        select("SELECT id, modelId, runtimeId FROM model_runtime_assignments") { assignmentMapper(it) }

    override fun addAssignment(modelId: String, runtimeId: String) {
        db.execSQL(
            "INSERT OR REPLACE INTO model_runtime_assignments(id, modelId, runtimeId) VALUES(?,?,?)",
            arrayOf("$modelId->$runtimeId", modelId, runtimeId)
        )
    }

    override fun assignment(modelId: String): ModelHubRuntimeAssignmentRecord? =
        select("SELECT id, modelId, runtimeId FROM model_runtime_assignments WHERE modelId = ?", arrayOf(modelId)) { assignmentMapper(it) }.firstOrNull()

    // ---- ModelHubStore: capability tests ----

    override fun capabilityTests(): List<ModelHubCapabilityTestRecord> =
        select("SELECT id, modelId, testType, prompt, result, detail, durationMs, createdAt FROM model_capability_tests") { capabilityTestMapper(it) }

    override fun saveCapabilityTest(record: ModelHubCapabilityTestRecord) {
        db.execSQL(
            "INSERT OR REPLACE INTO model_capability_tests(id, modelId, testType, prompt, result, detail, durationMs, createdAt) VALUES(?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(record.id, record.modelId, record.testType, record.prompt, record.result, record.detail, record.durationMs, record.createdAt)
        )
    }

    override fun capabilityTestsFor(modelId: String): List<ModelHubCapabilityTestRecord> =
        select("SELECT id, modelId, testType, prompt, result, detail, durationMs, createdAt FROM model_capability_tests WHERE modelId = ?", arrayOf(modelId)) { capabilityTestMapper(it) }
}

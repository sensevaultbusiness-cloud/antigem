package ai.antigem.data.modelhub

/**
 * Versioned schema for the modelhub persistence layer (spec §13).
 * VERSION 1 creates all 9 required tables; future versions add migrations.
 */
const val MODEL_HUB_DB_VERSION = 1

val MODEL_HUB_SCHEMA_V1: List<String> = listOf(
    "CREATE TABLE IF NOT EXISTS model_sources(id TEXT PRIMARY KEY, sourceId TEXT NOT NULL, name TEXT NOT NULL, enabled INTEGER NOT NULL DEFAULT 1, lastRefresh TEXT, createdAt TEXT NOT NULL, updatedAt TEXT)",
    "CREATE TABLE IF NOT EXISTS model_metadata_cache(id TEXT PRIMARY KEY, modelId TEXT NOT NULL, sourceId TEXT, sourceRepositoryId TEXT, modelName TEXT, publisher TEXT, sourceRevision TEXT, licenseClass TEXT, gated INTEGER NOT NULL DEFAULT 0, state TEXT, cachedAt TEXT)",
    "CREATE TABLE IF NOT EXISTS model_artifacts(id TEXT PRIMARY KEY, repoId TEXT NOT NULL, filePath TEXT NOT NULL, fileFormat TEXT, sizeBytes INTEGER NOT NULL, revision TEXT, sha256 TEXT, urlProvider TEXT, sidecars TEXT, runtimeCompatibility TEXT, memoryEstimate TEXT, license TEXT, required INTEGER NOT NULL DEFAULT 1)",
    "CREATE TABLE IF NOT EXISTS model_download_tasks(id TEXT PRIMARY KEY, modelId TEXT NOT NULL, filePath TEXT NOT NULL, status TEXT, totalBytes INTEGER NOT NULL, downloadedBytes INTEGER NOT NULL DEFAULT 0, etag TEXT, sha256 TEXT, url TEXT, destinationPath TEXT, revision TEXT, createdAt TEXT NOT NULL, updatedAt TEXT)",
    "CREATE TABLE IF NOT EXISTS model_installations(id TEXT PRIMARY KEY, modelId TEXT NOT NULL, variantId TEXT, hostId TEXT, storagePath TEXT, state TEXT, installedAt TEXT, removedAt TEXT)",
    "CREATE TABLE IF NOT EXISTS runtime_installations(id TEXT PRIMARY KEY, runtimeId TEXT NOT NULL, version TEXT, source TEXT, status TEXT, installedAt TEXT)",
    "CREATE TABLE IF NOT EXISTS model_hosts(id TEXT PRIMARY KEY, hostId TEXT NOT NULL, kind TEXT, label TEXT, paired INTEGER NOT NULL DEFAULT 0, lastSeen TEXT)",
    "CREATE TABLE IF NOT EXISTS model_runtime_assignments(id TEXT PRIMARY KEY, modelId TEXT NOT NULL, runtimeId TEXT NOT NULL)",
    "CREATE TABLE IF NOT EXISTS model_capability_tests(id TEXT PRIMARY KEY, modelId TEXT NOT NULL, testType TEXT, prompt TEXT, result TEXT, detail TEXT, durationMs INTEGER, createdAt TEXT)"
)

fun modelHubTableNames(): List<String> = listOf(
    "model_sources",
    "model_metadata_cache",
    "model_artifacts",
    "model_download_tasks",
    "model_installations",
    "runtime_installations",
    "model_hosts",
    "model_runtime_assignments",
    "model_capability_tests"
)

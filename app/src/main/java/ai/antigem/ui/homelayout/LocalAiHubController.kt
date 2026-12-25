package ai.antigem.ui.homelayout

import ai.antigem.data.installer.FileInstallEngine
import ai.antigem.data.installer.INSTALL_ENGINE_INSTALLED
import ai.antigem.data.installer.InstallEngine
import ai.antigem.data.modelhub.ModelHubDownloadTaskRecord
import ai.antigem.data.modelhub.ModelHubInstallationRecord
import ai.antigem.data.modelhub.ModelHubStore
import ai.antigem.ui.components.DownloadManager
import java.io.File

/**
 * Production wiring of the Local AI Hub tabs to the persisted modelhub state
 * (spec §11 / §13): every tab's list comes from the real [ModelHubStore]
 * (AndroidModelHubStore on the device), and the download / install path runs
 * through the real [DownloadManager] (.part resume, SHA-256 verify, atomic
 * promote) and [FileInstallEngine] (fail-closed digest check, idempotent).
 *
 * Pure Kotlin (no Compose) so the wiring is unit-testable on the JVM.
 */
class LocalAiHubController(
    private val store: ModelHubStore,
    private val stagingRoot: File,
    private val transport: DownloadManager.DownloadTransport = DownloadManager.UrlDownloadTransport,
    private val install: InstallEngine = FileInstallEngine(stagingRoot)
) {

    private class TaskControl(var paused: Boolean = false, var canceled: Boolean = false, var running: Boolean = false)

    private val controls = HashMap<String, TaskControl>()

    /** True while the task's download worker is in flight (the UI can show a live spinner). */
    fun isDownloadRunning(taskId: String): Boolean = controls[taskId]?.running == true

    // ---------- UI list mapping (one method per tab) ----------

    /** Discover tab: one row per cached model record (spec §11.1). */
    fun discoverModels(): List<LocalAiHubDiscoverModelUi> =
        store.models().map { m ->
            LocalAiHubDiscoverModelUi(
                id = m.id, modelId = m.id, name = m.modelName, publisher = m.publisher,
                licenseClass = m.licenseClass, gated = m.gated
            )
        }

    /** Installed tab: one row per installation record. */
    fun installedModels(): List<LocalAiHubInstalledModelUi> =
        store.installations().filter { it.state == "INSTALLED" || it.state == "LOADED" }.map { inst ->
            LocalAiHubInstalledModelUi(id = inst.id, modelId = inst.modelId, state = inst.state)
        }

    /** Running tab: loaded models with their runtime assignment. */
    fun runningModels(): List<LocalAiHubRunningModelUi> =
        store.models().filter { it.state == "LOADED" }.map { m ->
            val rt = store.assignment(m.id)?.runtimeId
            LocalAiHubRunningModelUi(id = m.id, modelId = m.id, runtimeId = rt, status = m.state)
        }

    /** Downloads tab: persisted download task records. */
    fun downloadTasks(): List<LocalAiHubDownloadTaskUi> =
        store.downloadTasks().map { t ->
            LocalAiHubDownloadTaskUi(
                id = t.id, modelId = t.modelId, filePath = t.filePath, status = t.status,
                totalBytes = t.totalBytes, downloadedBytes = t.downloadedBytes, revision = t.revision
            )
        }

    /** Runtimes tab: persisted runtime installs. */
    fun runtimes(): List<LocalAiHubRuntimeUi> =
        store.runtimeInstalls().map { r ->
            LocalAiHubRuntimeUi(id = r.id, runtimeId = r.runtimeId, version = r.version, status = r.status, installedAt = r.installedAt)
        }

    /** Hosts tab: persisted host records. */
    fun hosts(): List<LocalAiHubHostUi> =
        store.hosts().map { h ->
            LocalAiHubHostUi(id = h.id, hostId = h.hostId, kind = h.kind, label = h.label, paired = h.paired, lastSeen = h.lastSeen)
        }

    /** Sources tab: persisted source records. */
    fun sources(): List<LocalAiHubSourceUi> =
        store.sources().map { s ->
            LocalAiHubSourceUi(id = s.id, sourceId = s.sourceId, name = s.name, enabled = s.enabled, lastRefresh = s.lastRefresh)
        }

    /** LiteRT tab: the on-device LiteRT-LM runtime installs. */
    fun litertModels(): List<LocalAiHubLiteRtModelUi> =
        store.runtimeInstalls().filter { it.runtimeId == "litertlm" }.map { r ->
            LocalAiHubLiteRtModelUi(id = r.id, name = r.runtimeId, version = r.version, running = false)
        }

    /** One read of every tab's list (the panel loads it off the main thread). */
    data class HubSnapshot(
        val discover: List<LocalAiHubDiscoverModelUi>,
        val installed: List<LocalAiHubInstalledModelUi>,
        val running: List<LocalAiHubRunningModelUi>,
        val downloads: List<LocalAiHubDownloadTaskUi>,
        val runtimes: List<LocalAiHubRuntimeUi>,
        val hosts: List<LocalAiHubHostUi>,
        val sources: List<LocalAiHubSourceUi>,
        val litert: List<LocalAiHubLiteRtModelUi>
    )

    fun snapshot(): HubSnapshot =
        HubSnapshot(
            discoverModels(), installedModels(), runningModels(), downloadTasks(),
            runtimes(), hosts(), sources(), litertModels()
        )

    // ---------- actions ----------

    /** Hosts tab: records a refresh of the host's record (lastSeen).
     *  Remote health probes are not implemented; this only touches the persisted record. */
    fun refreshHost(hostId: String) {
        val h = store.hosts().firstOrNull { it.hostId == hostId } ?: return
        store.saveHost(h.copy(lastSeen = now()))
    }


    /** Sources tab: enable/disable persists through the store. */
    fun setSourceEnabled(sourceId: String, enabled: Boolean) {
        store.setSourceEnabled(sourceId, enabled)
    }

    /**
     * Starts a real download of one model file (spec §9): a task record is
     * persisted (DOWNLOADING), the file streams into a per-task staging dir
     * through [DownloadManager] (.part resume, SHA-256 verify, atomic promote)
     * on a worker thread, and a completed download is installed through
     * [FileInstallEngine] (digest fail-closed) and recorded as an installation.
     */
    fun startDownload(modelId: String, filePath: String, url: String?, sha256: String?, sizeBytes: Long): String {
        val id = "dl-" + System.nanoTime()
        store.saveDownloadTask(
            ModelHubDownloadTaskRecord(
                id = id, modelId = modelId, filePath = filePath, status = "DOWNLOADING",
                totalBytes = sizeBytes, downloadedBytes = 0, etag = null, sha256 = sha256, url = url,
                destinationPath = null, revision = null, createdAt = now(), updatedAt = now()
            )
        )
        // running is set synchronously (before the thread can start), so a worker is
        // visible from the moment startDownload returns and two workers can never
        // overlap on one task's staging dir
        controls[id] = TaskControl(running = true)
        Thread { runDownloadTask(id) }.apply { isDaemon = true }.start()
        return id
    }

    /** Pauses the task: the running loop stops at the next file; the staged `.part` stays for resume. */
    fun pause(taskId: String) {
        val c = controls[taskId] ?: return
        c.paused = true
        c.canceled = false
        setTaskStatus(taskId, "PAUSED")
    }

    /** Resumes a paused task: the `.part` file continues where it stopped (HTTP Range).
     *  A resume while a worker is still winding down is a no-op: only one worker
     *  per task may ever touch its staging dir. */
    fun resume(taskId: String) {
        val c = controls[taskId] ?: return
        if (c.paused && !c.running) {
            c.paused = false
            c.canceled = false
            c.running = true // synchronous: see startDownload
            setTaskStatus(taskId, "DOWNLOADING")
            Thread { runDownloadTask(taskId) }.apply { isDaemon = true }.start()
        }
    }

    /** Cancels the task and removes its staging directory (never an installed version). */
    fun cancel(taskId: String) {
        val c = controls[taskId] ?: return
        c.canceled = true
        c.paused = false
        setTaskStatus(taskId, "CANCELED")
        val rec = store.downloadTask(taskId) ?: return
        // only this task's staging dir, never the shared root or an installed version
        DownloadManager.cancel(downloadTaskOf(rec), File(stagingRoot, taskId))
    }

    /** Verifies the staged files' digests (spec §9.11) and records the outcome. */
    fun verify(taskId: String) {
        val rec = store.downloadTask(taskId) ?: return
        val failed = DownloadManager.verifyDigests(downloadTaskOf(rec), File(stagingRoot, taskId))
        setTaskStatus(taskId, if (failed.isEmpty()) "INTEGRITY_VERIFIED" else "INTEGRITY_FAILED")
    }

    // ---------- internals ----------

    private fun runDownloadTask(id: String) {
        val c = controls.getOrPut(id) { TaskControl() }
        try {
            runDownloadTaskLocked(id, c)
        } finally {
            c.running = false
        }
    }

    private fun runDownloadTaskLocked(id: String, c: TaskControl) {
        val rec = store.downloadTask(id) ?: return
        // a task that was canceled or paused before this run started does nothing —
        // in particular it must not re-create the staging dir a cancel just removed
        if (c.canceled || c.paused) return
        val task = downloadTaskOf(rec)
        val stageDir = File(stagingRoot, id)
        if (!stageDir.exists()) stageDir.mkdirs()
        val results = try {
            DownloadManager.download(
                task, stageDir, transport,
                isCanceled = { c.canceled || c.paused }
            )
        } catch (e: Exception) {
            // a worker crash must never leave a task stuck in DOWNLOADING (e.g. the
            // staging dir vanished under a canceled run)
            setTaskStatus(id, when {
                c.canceled -> "CANCELED"
                c.paused -> "PAUSED"
                else -> "FAILED"
            })
            return
        }
        val status = when {
            c.canceled -> "CANCELED"
            c.paused -> "PAUSED"
            results.all { it.ok } -> "COMPLETED"
            else -> "FAILED"
        }
        store.updateDownloadTask(id) { cur ->
            cur.copy(status = status, downloadedBytes = if (status == "COMPLETED") cur.totalBytes else cur.downloadedBytes, updatedAt = now())
        }
        if (status != "COMPLETED") return
        // install every downloaded file (fail-closed on digest mismatch, idempotent)
        for (f in task.files) {
            val staged = File(stageDir, f.filePath.substringAfterLast('/'))
            if (!staged.isFile) continue
            val installRecord = install.install(id, staged.absolutePath, f.sha256)
            if (installRecord.status == INSTALL_ENGINE_INSTALLED) {
                store.saveInstallation(
                    ModelHubInstallationRecord(
                        id = id, modelId = rec.modelId, variantId = rec.filePath, hostId = null,
                        storagePath = installRecord.finalPath, state = "INSTALLED",
                        installedAt = now(), removedAt = null
                    )
                )
            }
        }
    }

    private fun downloadTaskOf(rec: ModelHubDownloadTaskRecord): DownloadManager.DownloadTask =
        DownloadManager.DownloadTask(
            packageId = rec.id,
            files = listOf(
                DownloadManager.DownloadFile(
                    filePath = rec.filePath, sha256 = rec.sha256, url = rec.url, sizeBytes = rec.totalBytes
                )
            )
        )

    private fun setTaskStatus(id: String, status: String) {
        store.updateDownloadTask(id) { it.copy(status = status, updatedAt = now()) }
    }

    private fun now(): String = java.time.OffsetDateTime.now().toString()
}

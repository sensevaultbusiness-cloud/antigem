package ai.antigem.ui.homelayout

import ai.antigem.data.installer.FileInstallEngine
import ai.antigem.data.installer.InstallStateStore
import ai.antigem.data.modelhub.InMemoryModelHubStore
import ai.antigem.data.modelhub.ModelHubDownloadTaskRecord
import ai.antigem.data.modelhub.ModelHubHostRecord
import ai.antigem.data.modelhub.ModelHubInstallationRecord
import ai.antigem.data.modelhub.ModelHubModelRecord
import ai.antigem.data.modelhub.ModelHubRuntimeInstallRecord
import ai.antigem.data.modelhub.ModelHubSourceRecord
import ai.antigem.ui.components.DownloadManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The Local AI Hub wiring (spec §11 / §13 / §9): every tab list comes from the
 * real store, and the download action runs the real DownloadManager (.part
 * resume, digest verify, atomic promote) into a real FileInstallEngine.
 */
class LocalAiHubControllerTest {

    private lateinit var store: InMemoryModelHubStore
    private lateinit var staging: File

    @Before
    fun setUp() {
        store = InMemoryModelHubStore()
        staging = File.createTempFile("hub-staging", "").let { it.delete(); it.mkdirs(); it }
        InstallStateStore.detach()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { String.format("%02x", it.toInt() and 0xff) }

    /** Serves [body]; when [block] is set, the first open waits on its latch (to test pause/cancel). */
    private class FakeTransport(private val body: ByteArray, private val latch: CountDownLatch?) : DownloadManager.DownloadTransport {
        override fun open(url: String, offset: Long, headers: Map<String, String>): DownloadManager.DownloadResponse? {
            latch?.await(10, TimeUnit.SECONDS)
            val rest = if (offset > 0) body.sliceArray(offset.toInt() until body.size) else body.copyOf()
            val code = if (offset > 0) 206 else 200
            return DownloadManager.DownloadResponse(code, ByteArrayInputStream(rest), rest.size.toLong())
        }
    }

    private fun newController(transport: DownloadManager.DownloadTransport): LocalAiHubController =
        LocalAiHubController(store, staging, transport, FileInstallEngine(staging))

    /** Waits until the task's worker has fully stopped (deterministic pause/resume/cancel tests). */
    private fun awaitWorkerDone(c: LocalAiHubController, id: String) {
        val deadline = System.currentTimeMillis() + 10_000
        while (c.isDownloadRunning(id)) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("worker for $id never stopped")
            Thread.sleep(10)
        }
    }

    private fun awaitStatus(id: String, vararg statuses: String) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            val rec = store.downloadTask(id)
            if (rec != null && rec.status in statuses) return
            Thread.sleep(20)
        }
        throw AssertionError("task $id never reached ${statuses.toList()}, now ${store.downloadTask(id)?.status}")
    }

    private fun seedStore() {
        store.saveSource(ModelHubSourceRecord("src-1", "huggingface", "Hugging Face", true, null, "t", "t"))
        store.saveModel(
            ModelHubModelRecord(
                id = "unsloth/tiny", sourceId = "huggingface", sourceRepositoryId = "unsloth/tiny",
                modelName = "Tiny", publisher = "unsloth", sourceRevision = "rev1",
                licenseClass = "MIT", gated = false, state = "DISCOVERED", cachedAt = "t"
            )
        )
        store.saveModel(
            ModelHubModelRecord(
                id = "org/loaded", sourceId = "huggingface", sourceRepositoryId = "org/loaded",
                modelName = "Loaded", publisher = "org", sourceRevision = null,
                licenseClass = "MIT", gated = false, state = "LOADED", cachedAt = "t"
            )
        )
        store.addAssignment("org/loaded", "llamacpp")
        store.saveInstallation(
            ModelHubInstallationRecord("inst-1", "unsloth/tiny", "tiny.gguf", null, "/data/tiny", "INSTALLED", "t", null)
        )
        store.saveRuntimeInstall(ModelHubRuntimeInstallRecord("rt-1", "litertlm", "1.0", "builtin", "INSTALLED", "t"))
        store.saveHost(ModelHubHostRecord("h-1", "pc-1", "linux", "Workstation", false, null))
        store.saveDownloadTask(
            ModelHubDownloadTaskRecord(
                "dl-1", "unsloth/tiny", "tiny.gguf", "PAUSED", 100, 40, null, "abc", "u", null, null, "t", "t"
            )
        )
    }

    @Test
    fun tabListsComeFromThePersistedStore() {
        seedStore()
        val c = newController(FakeTransport(ByteArray(0), null))

        val discover = c.discoverModels()
        assertEquals(2, discover.size)
        val row = discover.first { it.modelId == "unsloth/tiny" }
        assertEquals("Tiny", row.name)
        assertEquals("unsloth", row.publisher)
        assertEquals("MIT", row.licenseClass)
        assertFalse(row.gated)

        val installed = c.installedModels()
        assertEquals(listOf("inst-1"), installed.map { it.id })
        assertEquals("INSTALLED", installed[0].state)

        val running = c.runningModels()
        assertEquals(listOf("org/loaded"), running.map { it.modelId })
        assertEquals("llamacpp", running[0].runtimeId)

        val downloads = c.downloadTasks()
        assertEquals(listOf("dl-1"), downloads.map { it.id })
        assertEquals("PAUSED", downloads[0].status)
        assertEquals(40L, downloads[0].downloadedBytes)

        assertEquals(listOf("rt-1"), c.runtimes().map { it.id })
        assertEquals(listOf("h-1"), c.hosts().map { it.id })
        assertEquals(listOf("src-1"), c.sources().map { it.id })
        assertEquals("Hugging Face", c.sources()[0].name)

        val litert = c.litertModels()
        assertEquals(1, litert.size)
        assertEquals("litertlm", litert[0].name)

        val snap = c.snapshot()
        assertEquals(2, snap.discover.size)
        assertEquals(1, snap.downloads.size)
        assertEquals(1, snap.sources.size)
    }

    @Test
    fun setSourceEnabledPersists() {
        seedStore()
        val c = newController(FakeTransport(ByteArray(0), null))
        c.setSourceEnabled("src-1", false)
        assertFalse(store.source("src-1")!!.enabled)
        c.setSourceEnabled("src-1", true)
        assertTrue(store.source("src-1")!!.enabled)
    }

    @Test
    fun refreshHostTouchesTheRecord() {
        seedStore()
        val c = newController(FakeTransport(ByteArray(0), null))
        c.refreshHost("pc-1")
        assertNotNull(store.host("h-1")!!.lastSeen)
    }

    @Test
    fun downloadCompletesVerifiesAndInstalls() {
        val body = "tiny but real weights".toByteArray()
        val c = newController(FakeTransport(body, null))
        val id = c.startDownload(
            modelId = "unsloth/tiny", filePath = "tiny.gguf",
            url = "https://example.com/tiny.gguf", sha256 = sha256(body), sizeBytes = body.size.toLong()
        )
        awaitStatus(id, "COMPLETED")
        val rec = store.downloadTask(id)!!
        assertEquals("COMPLETED", rec.status)
        assertEquals(body.size.toLong(), rec.downloadedBytes)
        assertEquals(body.size.toLong(), rec.totalBytes)
        // the staged file passed the digest check and was installed for real
        val installation = store.installationForModel("unsloth/tiny")
        assertNotNull(installation)
        assertEquals("INSTALLED", installation!!.state)
        assertTrue(installation.storagePath!!.isNotBlank())
        assertTrue(File(installation.storagePath!!).isFile)
        assertEquals(body.size.toLong(), File(installation.storagePath!!).length())
        // re-verify: the staged file still matches the published digest
        c.verify(id)
        assertEquals("INTEGRITY_VERIFIED", store.downloadTask(id)!!.status)
    }

    @Test
    fun pauseAndResumeARealDownload() {
        val body = ByteArray(4096) { 'w'.code.toByte() }
        val latch = CountDownLatch(1)
        val c = newController(FakeTransport(body, latch))
        val id = c.startDownload(
            modelId = "unsloth/tiny", filePath = "tiny.gguf",
            url = "https://example.com/tiny.gguf", sha256 = sha256(body), sizeBytes = body.size.toLong()
        )
        c.pause(id)
        assertEquals("PAUSED", store.downloadTask(id)!!.status)
        latch.countDown() // the in-flight transport answers; the run stops at the control
        awaitWorkerDone(c, id) // the first worker must be gone before a resume starts another
        c.resume(id)
        awaitStatus(id, "COMPLETED")
        assertEquals("COMPLETED", store.downloadTask(id)!!.status)
    }

    @Test
    fun cancelRemovesOnlyThatTasksStaging() {
        val body = "cancel me".toByteArray()
        val latch = CountDownLatch(1)
        val c = newController(FakeTransport(body, latch))
        val other = File(staging, "keep-me").apply { writeText("other tasks staging") }
        val id = c.startDownload(
            modelId = "unsloth/tiny", filePath = "tiny.gguf",
            url = "https://example.com/tiny.gguf", sha256 = sha256(body), sizeBytes = body.size.toLong()
        )
        c.cancel(id)
        assertEquals("CANCELED", store.downloadTask(id)!!.status)
        latch.countDown()
        // wait for the worker to settle, then check the staging cleanup
        awaitWorkerDone(c, id)
        assertFalse(File(staging, id).exists())
        assertTrue(other.exists()) // the shared staging root survives
        // a canceled download must never install
        assertFalse(store.installations().any { it.modelId == "unsloth/tiny" })
        assertFalse(InstallStateStore.get(id)?.status == "INSTALLED")
    }

    @Test
    fun verifyReportsIntegrityFailure() {
        // a task whose staged file does not match the published digest fails verification
        val id = "dl-bad"
        val dir = File(staging, id).apply { mkdirs() }
        File(dir, "tiny.gguf").writeText("tampered")
        store.saveDownloadTask(
            ModelHubDownloadTaskRecord(
                id = id, modelId = "unsloth/tiny", filePath = "tiny.gguf", status = "COMPLETED",
                totalBytes = 9, downloadedBytes = 9, etag = null, sha256 = "deadbeef",
                url = null, destinationPath = null, revision = null, createdAt = "t", updatedAt = "t"
            )
        )
        val c = newController(FakeTransport(ByteArray(0), null))
        c.verify(id)
        assertEquals("INTEGRITY_FAILED", store.downloadTask(id)!!.status)
    }
}

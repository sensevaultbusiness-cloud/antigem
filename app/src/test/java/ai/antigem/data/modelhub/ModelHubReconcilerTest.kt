package ai.antigem.data.modelhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelHubReconcilerTest {

    @Test
    fun missingInstallationFileIsMarkedNeedsRepair() {
        val store = InMemoryModelHubStore()
        store.saveInstallation(
            ModelHubInstallationRecord(
                id = "inst1",
                modelId = "m1",
                variantId = "hf-1",
                hostId = null,
                storagePath = "/data/model.gguf",
                state = ModelInstallState.INSTALLED.name,
                installedAt = "2026-01-01T00:00:00Z",
                removedAt = null
            )
        )
        val actions = reconcile(store) { false }
        assertEquals(1, actions.size)
        assertEquals("installation", actions[0].kind)
        assertEquals("installation inst1 file missing -> NEEDS_REPAIR", actions[0].detail)
        assertEquals("NEEDS_REPAIR", store.installation("inst1")?.state)
    }

    @Test
    fun presentInstallationFileIsLeftAlone() {
        val store = InMemoryModelHubStore()
        store.saveInstallation(
            ModelHubInstallationRecord(
                id = "inst1",
                modelId = "m1",
                variantId = "hf-1",
                hostId = null,
                storagePath = "/data/model.gguf",
                state = ModelInstallState.INSTALLED.name,
                installedAt = "2026-01-01T00:00:00Z",
                removedAt = null
            )
        )
        val actions = reconcile(store) { true }
        assertEquals(0, actions.size)
        assertEquals(ModelInstallState.INSTALLED.name, store.installation("inst1")?.state)
    }

    @Test
    fun missingFileOfResumableDownloadTaskIsReported() {
        val store = InMemoryModelHubStore()
        store.saveDownloadTask(
            ModelHubDownloadTaskRecord(
                id = "t1",
                modelId = "m1",
                filePath = "models/llama.part",
                status = "PAUSED",
                totalBytes = 100,
                downloadedBytes = 40,
                etag = null,
                sha256 = null,
                url = null,
                destinationPath = "/data/llama.part",
                revision = null,
                createdAt = "2026-01-01T00:00:00Z",
                updatedAt = "2026-01-01T00:00:00Z"
            )
        )
        val actions = reconcile(store) { false }
        assertEquals(1, actions.size)
        assertEquals("download", actions[0].kind)
        assertEquals("download task t1 file missing -> resumable", actions[0].detail)
    }

    @Test
    fun nonResumableTasksAreNotReported() {
        val store = InMemoryModelHubStore()
        store.saveDownloadTask(
            ModelHubDownloadTaskRecord(
                id = "t1",
                modelId = "m1",
                filePath = "models/llama.part",
                status = "RUNNING",
                totalBytes = 100,
                downloadedBytes = 10,
                etag = null,
                sha256 = null,
                url = null,
                destinationPath = null,
                revision = null,
                createdAt = "2026-01-01T00:00:00Z",
                updatedAt = "2026-01-01T00:00:00Z"
            )
        )
        val actions = reconcile(store) { false }
        assertEquals(0, actions.size)
    }

    @Test
    fun presentResumableDownloadFileIsNotReported() {
        val store = InMemoryModelHubStore()
        store.saveDownloadTask(
            ModelHubDownloadTaskRecord(
                id = "t1",
                modelId = "m1",
                filePath = "models/llama.part",
                status = "RESUMABLE",
                totalBytes = 100,
                downloadedBytes = 10,
                etag = null,
                sha256 = null,
                url = null,
                destinationPath = "/data/llama.part",
                revision = null,
                createdAt = "2026-01-01T00:00:00Z",
                updatedAt = "2026-01-01T00:00:00Z"
            )
        )
        val actions = reconcile(store) { true }
        assertEquals(0, actions.size)
    }
}

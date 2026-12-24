package ai.antigem.data.modelhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelHubRepositoryTest {

    private fun model(sourceRepositoryId: String, gated: Boolean = false) = CanonicalModel(
        canonicalFamilyId = "fam",
        sourceId = "huggingface",
        sourceRepositoryId = sourceRepositoryId,
        modelName = "Model $sourceRepositoryId",
        publisher = "pub",
        sourceFetchedAt = "2026-01-01",
        gated = gated
    )

    @Test
    fun upsertModelStoresRecordKeyedBySourceRepositoryId() {
        val store = InMemoryModelHubStore()
        val r = ModelHubRepository(store)
        r.upsertModel(model("meta-llama/Llama-3.2-3B"))
        val stored = store.model("meta-llama/Llama-3.2-3B")
        assertEquals("meta-llama/Llama-3.2-3B", stored?.id)
        assertEquals("Model meta-llama/Llama-3.2-3B", stored?.modelName)
        assertEquals(ModelInstallState.DISCOVERED.name, stored?.state)
        assertEquals("UNKNOWN", stored?.licenseClass)
        assertEquals(false, stored?.gated)
    }

    @Test
    fun advanceModelStateRejectsAccessCheckWithoutGate() {
        val store = InMemoryModelHubStore()
        val r = ModelHubRepository(store)
        r.upsertModel(model("m1"))
        assertFalse(r.advanceModelState("m1", "ACCESS_CHECK_REQUIRED"))
        assertEquals(ModelInstallState.DISCOVERED.name, store.model("m1")?.state)
    }

    @Test
    fun advanceModelStateAllowsAccessCheckForGatedModel() {
        val store = InMemoryModelHubStore()
        val r = ModelHubRepository(store)
        r.upsertModel(model("m1", gated = true))
        assertTrue(r.advanceModelState("m1", "ACCESS_CHECK_REQUIRED"))
        assertEquals("ACCESS_CHECK_REQUIRED", store.model("m1")?.state)
    }

    @Test
    fun advanceModelStateRejectsIllegalTransitions() {
        val store = InMemoryModelHubStore()
        val r = ModelHubRepository(store)
        r.upsertModel(model("m1"))
        assertFalse(r.advanceModelState("m1", "REMOVED"))
        assertFalse(r.advanceModelState("m1", "NOT_A_STATE"))
        assertFalse(r.advanceModelState("missing", "REMOVED"))
    }

    @Test
    fun resolveArtifactMatchesRepoIdAndFilePath() {
        val store = InMemoryModelHubStore()
        store.saveArtifact(
            ModelHubArtifactRecord(
                id = "hf-1",
                repoId = "meta-llama/Llama-3.2-3B",
                filePath = "models/llama-3.2-3b.gguf",
                fileFormat = "GGUF",
                sizeBytes = 1900000,
                revision = null,
                sha256 = null,
                urlProvider = "huggingface",
                sidecars = emptyList(),
                runtimeCompatibility = emptyList(),
                memoryEstimate = null,
                license = null,
                required = true
            )
        )
        val r = ModelHubRepository(store)
        assertEquals("hf-1", r.resolveArtifact("meta-llama/Llama-3.2-3B", "models/llama-3.2-3b.gguf")?.id)
        assertNull(r.resolveArtifact("meta-llama/Llama-3.2-3B", "models/missing.gguf"))
    }

    @Test
    fun assignmentsAreStoredAndLookedUpByModel() {
        val store = InMemoryModelHubStore()
        val r = ModelHubRepository(store)
        r.addAssignment("m1", "llamacpp")
        assertEquals("llamacpp", r.assignment("m1")?.runtimeId)
    }

    @Test
    fun recordCapabilityTestIsStored() {
        val store = InMemoryModelHubStore()
        val r = ModelHubRepository(store)
        r.recordCapabilityTest(
            ModelHubCapabilityTestRecord(
                id = "t1",
                modelId = "m1",
                testType = "inference",
                prompt = null,
                result = "PASS",
                detail = null,
                durationMs = 5L,
                createdAt = "2026-01-01T00:00:00Z"
            )
        )
        val tests = store.capabilityTestsFor("m1")
        assertEquals(1, tests.size)
        assertEquals("PASS", tests[0].result)
    }
}

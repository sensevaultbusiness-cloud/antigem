package ai.antigem.data.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeAdapterRegistryTest {

    @Test
    fun allRuntimeAdapters() {
        assertEquals(9, ALL_RUNTIME_ADAPTERS.size)
    }

    @Test
    fun allRuntimeAdaptersComeFromTheCatalog() {
        assertEquals(RUNTIME_CATALOG.map { it.id }.toSet(), ALL_RUNTIME_ADAPTERS.map { it.id }.toSet())
    }

    @Test
    fun llamacppSupportsGgufOnly() {
        val l = RUNTIME_ADAPTERS.first { it.id == "llamacpp" }
        assertEquals(listOf("GGUF"), l.artifactFormats)
    }

    @Test
    fun vllmSupportsSafetensorsAndTransformers() {
        val v = RUNTIME_ADAPTERS.first { it.id == "vllm" }
        assertEquals(setOf("safetensors", "Transformers"), v.artifactFormats.toSet())
    }

    @Test
    fun mlcOnlySupportsMlPackage() {
        val m = RUNTIME_ADAPTERS.first { it.id == "mlc" }
        assertEquals(listOf("MLC package"), m.artifactFormats)
    }

    @Test
    fun runtimeAdaptersForFiltersByArtifactFormat() {
        val gguf = runtimeAdaptersFor("GGUF")
        assertEquals(1, gguf.size)
        assertEquals("llamacpp", gguf[0].id)
    }

    @Test
    fun restrictionsRecordNoFakeUniversality() {
        val t = RUNTIME_ADAPTERS.first { it.id == "transformers-host" }
        assertTrue(t.restrictions.any { it.contains("not a runtime") })
        assertTrue(t.securityRequirements.any { it.contains("least privilege") })
    }
}

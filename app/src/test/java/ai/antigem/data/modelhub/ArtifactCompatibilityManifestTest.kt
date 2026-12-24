package ai.antigem.data.modelhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtifactCompatibilityManifestTest {

    @Test
    fun ggufRequiresLlamaCppAndOllama() {
        val ids = compatibleRuntimesFor("GGUF")
        assertTrue(ids.contains("llamacpp"))
        assertTrue(ids.contains("ollama"))
        assertFalse(ids.contains("vllm"))
    }

    @Test
    fun unknownFormatHasNoRequiredRuntimes() {
        assertTrue(compatibleRuntimesFor("unknown").isEmpty())
    }
}

package ai.antigem.data.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeSelectionTest {

    @Test
    fun ggufCandidatesIncludeLlamaCppAndOllama() {
        val ids = candidateRuntimesFor("GGUF").map { it.id }
        assertTrue(ids.contains("llamacpp"))
        assertTrue(ids.contains("ollama"))
    }

    @Test
    fun safetensorsCandidatesIncludeVllmSglangTransformers() {
        val ids = candidateRuntimesFor("safetensors").map { it.id }
        assertTrue(ids.contains("vllm"))
        assertTrue(ids.contains("sglang"))
        assertTrue(ids.contains("transformers-host"))
    }

    @Test
    fun onnxOnlyOnnxRuntime() {
        val ids = candidateRuntimesFor("ONNX").map { it.id }
        assertEquals(listOf("onnxruntime"), ids)
    }

    @Test
    fun unknownFormatHasNoCandidates() {
        assertTrue(candidateRuntimesFor("unknown-format").isEmpty())
    }
}

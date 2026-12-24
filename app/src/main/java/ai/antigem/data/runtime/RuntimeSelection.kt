package ai.antigem.data.runtime

/**
 * Runtime selection matrix (spec Feature G §6.9).
 *
 * Each runtime lists the artifact formats it can serve and the important restriction.
 */
data class RuntimeOption(
    val id: String,
    val name: String,
    val artifactFormats: List<String>,
    val restriction: String
)

val RUNTIME_SELECTION: List<RuntimeOption> = listOf(
    RuntimeOption("llamacpp", "llama.cpp", listOf("GGUF"), "Requires GGUF chat template; split shards/sidecars"),
    RuntimeOption("ollama", "Ollama", listOf("GGUF", "Ollama package"), "Preserves package/template semantics"),
    RuntimeOption("vllm", "vLLM", listOf("safetensors", "Transformers"), "Host GPU; bind loopback/private network; tool use must be verified"),
    RuntimeOption("sglang", "SGLang", listOf("safetensors", "Transformers"), "Optional Linux GPU host adapter"),
    RuntimeOption("mlx-lm", "MLX-LM", listOf("MLX weights"), "Apple Silicon host only; experimental/loopback only"),
    RuntimeOption("transformers-host", "Transformers host", listOf("safetensors", "Transformers"), "Linux GPU host adapter; trust_remote_code=false by default"),
    RuntimeOption("onnxruntime", "ONNX Runtime", listOf("ONNX"), "Only when model graph/task supported"),
    RuntimeOption("litertlm", "LiteRT-LM", listOf(".litertlm"), "Keep existing AntiGem path; chat-only limitations remain visible")
)

/** Candidate runtimes for an artifact format. */
fun candidateRuntimesFor(artifactFormat: String): List<RuntimeOption> =
    RUNTIME_SELECTION.filter { it.artifactFormats.contains(artifactFormat) }

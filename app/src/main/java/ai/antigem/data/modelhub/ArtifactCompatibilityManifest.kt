package ai.antigem.data.modelhub

/**
 * Per-artifact compatibility manifest (spec Feature G §G-H.4).
 *
 * Each artifact format lists its required runtimes and restrictions.
 */
data class ArtifactCompatibility(
    val artifactFormat: String,
    val requiredRuntimes: List<String>,
    val optionalRuntimes: List<String>,
    val restrictions: List<String>
)

val ARTIFACT_COMPATIBILITY: List<ArtifactCompatibility> = listOf(
    ArtifactCompatibility(
        artifactFormat = "GGUF",
        requiredRuntimes = listOf("llamacpp", "ollama"),
        optionalRuntimes = listOf("vllm", "sglang", "transformers-host", "mlx-lm"),
        restrictions = listOf("Requires GGUF chat template; handle split shards/sidecars")
    ),
    ArtifactCompatibility(
        artifactFormat = "safetensors",
        requiredRuntimes = listOf("vllm", "sglang", "transformers-host"),
        optionalRuntimes = listOf("llamacpp", "ollama", "mlx-lm"),
        restrictions = listOf("safetensors is a weight format, not a runtime")
    ),
    ArtifactCompatibility(
        artifactFormat = "ONNX",
        requiredRuntimes = listOf("onnxruntime"),
        optionalRuntimes = listOf(),
        restrictions = listOf("Only when model graph/task supported")
    ),
    ArtifactCompatibility(
        artifactFormat = "MLX weights",
        requiredRuntimes = listOf("mlx-lm"),
        optionalRuntimes = listOf(),
        restrictions = listOf("Apple Silicon host only; experimental/loopback only")
    ),
    ArtifactCompatibility(
        artifactFormat = ".litertlm",
        requiredRuntimes = listOf("litertlm"),
        optionalRuntimes = listOf(),
        restrictions = listOf("Keep existing AntiGem path; chat-only limitations remain visible")
    ),
    ArtifactCompatibility(
        artifactFormat = "Ollama package",
        requiredRuntimes = listOf("ollama"),
        optionalRuntimes = listOf(),
        restrictions = listOf("Preserve package/tag and template semantics")
    )
)

/** Required runtimes for an artifact format. */
fun compatibleRuntimesFor(artifactFormat: String): List<String> =
    ARTIFACT_COMPATIBILITY.firstOrNull { it.artifactFormat == artifactFormat }?.requiredRuntimes ?: emptyList()

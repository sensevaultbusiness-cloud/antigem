package ai.antigem.data.runtime

/**
 * Runtime adapter registry (spec Feature G §6.2–§6.8).
 *
 * Each runtime records its host scope, supported artifact formats, restrictions,
 * security requirements and verification requirements.
 */
data class RuntimeAdapterInfo(
    val id: String,
    val name: String,
    val hostScope: String,
    val artifactFormats: List<String>,
    val restrictions: List<String>,
    val securityRequirements: List<String>,
    val verificationRequirements: List<String>
)

val RUNTIME_ADAPTERS: List<RuntimeAdapterInfo> = listOf(
    RuntimeAdapterInfo(
        id = "llamacpp",
        name = "llama.cpp",
        hostScope = "Android arm64-v8a / Linux host",
        artifactFormats = listOf("GGUF"),
        restrictions = listOf("Requires GGUF chat template; handle split shards/sidecars"),
        securityRequirements = listOf("Server binds to loopback by default; random/private port plus local auth token"),
        verificationRequirements = listOf("Pinned source revision and reproducible build; real tool-call test before agent-capable; health/status endpoint monitored; stop when idle per user preference")
    ),
    RuntimeAdapterInfo(
        id = "ollama",
        name = "Ollama",
        hostScope = "Compatible Linux/Windows/macOS host; Android only when verified",
        artifactFormats = listOf("GGUF", "Ollama package"),
        restrictions = listOf("Preserve package/tag and template semantics; do not convert Ollama packages to GGUF"),
        securityRequirements = listOf("Existing user-owned Ollama host or verified local install; loop/private bind; paired-host auth for remote"),
        verificationRequirements = listOf("List models, inspect metadata, pull with progress, stream progress, health-check the host; preserve package metadata")
    ),
    RuntimeAdapterInfo(
        id = "vllm",
        name = "vLLM",
        hostScope = "Linux GPU host only",
        artifactFormats = listOf("safetensors", "Transformers"),
        restrictions = listOf("Tool calling is model/template dependent; verify real tool-call round trips"),
        securityRequirements = listOf("Official docs warn --api-key does not protect every path; bind to loopback/private network or authenticated reverse proxy"),
        verificationRequirements = listOf("Pin version; record supported hardware/model architecture; OpenAI API tests; Anthropic Messages API only if documented and tested")
    ),
    RuntimeAdapterInfo(
        id = "sglang",
        name = "SGLang",
        hostScope = "Optional Linux GPU host",
        artifactFormats = listOf("safetensors", "Transformers"),
        restrictions = listOf("Optional; implement only after confirming current official support"),
        securityRequirements = listOf("Pin version; validate launch configuration; provide health checks; loop/private bind"),
        verificationRequirements = listOf("OpenAI API tests; do not promise Anthropic Messages API compatibility unless tested")
    ),
    RuntimeAdapterInfo(
        id = "mlx-lm",
        name = "MLX-LM",
        hostScope = "Apple Silicon Mac host only",
        artifactFormats = listOf("MLX weights"),
        restrictions = listOf("MLX-LM is experimental and not recommended for production; loopback/development-only unless hardened authenticated wrapper"),
        securityRequirements = listOf("Keep loopback/development-only; remote pairing requires authenticated wrapper"),
        verificationRequirements = listOf("Verify supported API routes and model compatibility for the installed MLX-LM version")
    ),
    RuntimeAdapterInfo(
        id = "mlc",
        name = "MLC LLM",
        hostScope = "Only officially or reproducibly packaged MLC variants for the target Android ABI/GPU",
        artifactFormats = listOf("MLC package"),
        restrictions = listOf("Do not claim arbitrary GGUF or safetensors models can be loaded by MLC"),
        securityRequirements = listOf("Run model servers with least privilege; bind loopback by default"),
        verificationRequirements = listOf("Model package/runtime version compatibility and GPU backend checks; mark incompatible models as incompatible")
    ),
    RuntimeAdapterInfo(
        id = "transformers-host",
        name = "Transformers host",
        hostScope = "Linux GPU host adapter or other explicitly tested backend",
        artifactFormats = listOf("safetensors", "Transformers"),
        restrictions = listOf("safetensors is a weight format, not a runtime; trust_remote_code=false by default; unsupported architecture must be reported"),
        securityRequirements = listOf("Run with least privilege; bind loopback by default; remote access requires explicit pairing/authenticated TLS"),
        verificationRequirements = listOf("Resolve tokenizer, config, custom architecture code and dependencies as a package manifest; verify backend support")
    )
)

/** All runtime adapters. */
val ALL_RUNTIME_ADAPTERS: List<RuntimeAdapterInfo> get() = RUNTIME_ADAPTERS

/** Runtime adapters for an artifact format. */
fun runtimeAdaptersFor(artifactFormat: String): List<RuntimeAdapterInfo> =
    RUNTIME_ADAPTERS.filter { it.artifactFormats.contains(artifactFormat) }

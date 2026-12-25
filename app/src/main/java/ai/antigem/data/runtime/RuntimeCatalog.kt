package ai.antigem.data.runtime

/**
 * The single source of truth for the runtime matrix (spec Feature G §6.2–§6.9).
 *
 * One record per runtime carries everything the two derived lists need:
 * - [selectionArtifactFormats] for the selection matrix (RuntimeSelection),
 * - [adapterArtifactFormats] for the adapter registry (RuntimeAdapterRegistry),
 *   which is deliberately narrower for runtimes like Ollama (an Ollama package
 *   is not an adapter-format GGUF), and
 * - the restriction / security / verification requirements shared by both.
 *
 * RuntimeSelection.RUNTIME_SELECTION and RuntimeAdapterRegistry.RUNTIME_ADAPTERS
 * are projections of this catalog; they must not carry independent copies
 * (Batch 2 audit: the lists used to drift).
 */
data class RuntimeCatalogEntry(
    val id: String,
    val name: String,
    val hostScope: String,
    val selectionArtifactFormats: List<String>,
    val adapterArtifactFormats: List<String>,
    val restrictions: List<String>,
    val securityRequirements: List<String>,
    val verificationRequirements: List<String>
)

val RUNTIME_CATALOG: List<RuntimeCatalogEntry> = listOf(
    RuntimeCatalogEntry(
        id = "llamacpp", name = "llama.cpp", hostScope = "Android arm64-v8a / Linux host",
        selectionArtifactFormats = listOf("GGUF"), adapterArtifactFormats = listOf("GGUF"),
        restrictions = listOf("Requires GGUF chat template; split shards/sidecars"),
        securityRequirements = listOf("Server binds to loopback by default; random/private port plus local auth token"),
        verificationRequirements = listOf(
            "Pinned source revision and reproducible build; real tool-call test before agent-capable; " +
                "health/status endpoint monitored; stop when idle per user preference"
        )
    ),
    RuntimeCatalogEntry(
        id = "ollama", name = "Ollama", hostScope = "Compatible Linux/Windows/macOS host; Android only when verified",
        selectionArtifactFormats = listOf("GGUF", "Ollama package"), adapterArtifactFormats = listOf("Ollama package"),
        restrictions = listOf("Preserve package/tag and template semantics; do not convert Ollama packages to GGUF"),
        securityRequirements = listOf(
            "Existing user-owned Ollama host or verified local install; loop/private bind; paired-host auth for remote"
        ),
        verificationRequirements = listOf(
            "List models, inspect metadata, pull with progress, stream progress, health-check the host; preserve package metadata"
        )
    ),
    RuntimeCatalogEntry(
        id = "vllm", name = "vLLM", hostScope = "Linux GPU host only",
        selectionArtifactFormats = listOf("safetensors", "Transformers"), adapterArtifactFormats = listOf("safetensors", "Transformers"),
        restrictions = listOf("Host GPU; bind loopback/private network; tool use must be verified"),
        securityRequirements = listOf(
            "Official docs warn --api-key does not protect every path; bind to loopback/private network or authenticated reverse proxy"
        ),
        verificationRequirements = listOf(
            "Pin version; record supported hardware/model architecture; OpenAI API tests; Anthropic Messages API only if documented and tested"
        )
    ),
    RuntimeCatalogEntry(
        id = "sglang", name = "SGLang", hostScope = "Optional Linux GPU host adapter",
        selectionArtifactFormats = listOf("safetensors", "Transformers"), adapterArtifactFormats = listOf("safetensors", "Transformers"),
        restrictions = listOf("Optional; implement only after confirming current official support"),
        securityRequirements = listOf("Pin version; validate launch configuration; provide health checks; loop/private bind"),
        verificationRequirements = listOf("OpenAI API tests; do not promise Anthropic Messages API compatibility unless tested")
    ),
    RuntimeCatalogEntry(
        id = "mlx-lm", name = "MLX-LM", hostScope = "Apple Silicon Mac host only",
        selectionArtifactFormats = listOf("MLX weights"), adapterArtifactFormats = listOf("MLX weights"),
        restrictions = listOf(
            "MLX-LM is experimental and not recommended for production; loopback/development-only unless hardened authenticated wrapper"
        ),
        securityRequirements = listOf("Keep loopback/development-only; remote pairing requires authenticated wrapper"),
        verificationRequirements = listOf("Verify supported API routes and model compatibility for the installed MLX-LM version")
    ),
    RuntimeCatalogEntry(
        id = "mlc", name = "MLC LLM", hostScope = "Only officially or reproducibly packaged MLC variants for the target Android ABI/GPU",
        selectionArtifactFormats = listOf("MLC package"), adapterArtifactFormats = listOf("MLC package"),
        restrictions = listOf("Do not claim arbitrary GGUF or safetensors models can be loaded by MLC"),
        securityRequirements = listOf("Run model servers with least privilege; bind loopback by default"),
        verificationRequirements = listOf(
            "Model package/runtime version compatibility and GPU backend checks; mark incompatible models as incompatible"
        )
    ),
    RuntimeCatalogEntry(
        id = "transformers-host", name = "Transformers host", hostScope = "Linux GPU host adapter or other explicitly tested backend",
        selectionArtifactFormats = listOf("safetensors", "Transformers"), adapterArtifactFormats = listOf("safetensors", "Transformers"),
        restrictions = listOf("safetensors is a weight format, not a runtime; trust_remote_code=false by default; unsupported architecture must be reported"),
        securityRequirements = listOf(
            "Run with least privilege; bind to loopback by default; remote access requires explicit pairing or authenticated TLS"
        ),
        verificationRequirements = listOf(
            "Resolve tokenizer, config, custom architecture code and dependencies as a package manifest; verify backend support"
        )
    ),
    RuntimeCatalogEntry(
        id = "onnxruntime", name = "ONNX Runtime", hostScope = "Host runtime adapter",
        selectionArtifactFormats = listOf("ONNX"), adapterArtifactFormats = listOf("ONNX"),
        restrictions = listOf("Only when model graph/task supported"),
        securityRequirements = listOf("Bind loopback by default; run with least privilege"),
        verificationRequirements = listOf("Verify model graph/task support before load")
    ),
    RuntimeCatalogEntry(
        id = "litertlm", name = "LiteRT-LM", hostScope = "On-device Android (existing AntiGem LiteRT path)",
        selectionArtifactFormats = listOf(".litertlm"), adapterArtifactFormats = listOf(".litertlm"),
        restrictions = listOf("Keep existing AntiGem path; chat-only limitations remain visible"),
        securityRequirements = listOf("Existing on-device runtime sandbox; no network server"),
        verificationRequirements = listOf("Keep existing AntiGem verification path")
    )
)

/** A runtime option (the selection matrix, spec Feature G §6.9). */
fun RuntimeCatalogEntry.asRuntimeOption(): RuntimeOption =
    RuntimeOption(id, name, selectionArtifactFormats, restrictions.joinToString("; "))

/** A runtime adapter (spec Feature G §6.2–§6.8). */
fun RuntimeCatalogEntry.asAdapterInfo(): RuntimeAdapterInfo =
    RuntimeAdapterInfo(
        id, name, hostScope, adapterArtifactFormats, restrictions, securityRequirements, verificationRequirements
    )

package ai.antigem.data.agent

/**
 * Per-model Claude Code compatibility display data (spec Feature G §G-H.6).
 *
 * Shows the user what is certified, the protocol route, runtime, tool calling status,
 * streaming/vision/reasoning/parallel status, and the exact tested artifact metadata.
 */
data class ClaudeCodeCompatibilityView(
    val modelId: String,
    val claudeCodeStatus: String,
    val protocolRoute: String,
    val runtime: String,
    val toolCalling: String,
    val streaming: Boolean,
    val vision: Boolean,
    val reasoning: Boolean,
    val parallelToolCalling: Boolean,
    val exactRevision: String,
    val quantization: String,
    val host: String,
    val runtimeVersion: String,
    val cliVersion: String,
    val lastCertificationDate: String,
    val passRate: Double,
    val knownLimitations: List<String>
)

val DEFAULT_CLAUDE_CODE_COMPATIBILITY_VIEWS: List<ClaudeCodeCompatibilityView> = listOf(
    ClaudeCodeCompatibilityView(
        modelId = "model-id",
        claudeCodeStatus = "Not tested",
        protocolRoute = "native Anthropic",
        runtime = "llama.cpp",
        toolCalling = "unavailable",
        streaming = false,
        vision = false,
        reasoning = false,
        parallelToolCalling = false,
        exactRevision = "unknown",
        quantization = "unknown",
        host = "unknown",
        runtimeVersion = "unknown",
        cliVersion = "unknown",
        lastCertificationDate = "unknown",
        passRate = 0.0,
        knownLimitations = listOf("Not tested")
    )
)

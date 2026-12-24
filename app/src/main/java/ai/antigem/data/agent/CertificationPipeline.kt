package ai.antigem.data.agent

/**
 * Mandatory certification test pipeline (spec Feature G §G-H.5).
 *
 * Every model selected for Claude Code must be tested on its exact artifact, host, runtime,
 * adapter, template and CLI version, in a disposable repository.
 */
data class CertificationStage(
    val id: String,
    val title: String,
    val checks: List<String>
)

data class ClaudeCodeCliTask(
    val step: Int,
    val description: String
)

val CERTIFICATION_STAGES: List<CertificationStage> = listOf(
    CertificationStage(
        id = "stage1-artifact-runtime",
        title = "Stage 1 — Artifact/runtime",
        checks = listOf(
            "Verify all files/shards/sidecars and checksums.",
            "Verify tokenizer and template load.",
            "Verify architecture, runtime version, ABI and quantization backend.",
            "Start runtime and wait for a genuine ready/health response.",
            "Confirm the loaded model revision equals the selected revision.",
            "Run generation, stop and restart tests."
        )
    ),
    CertificationStage(
        id = "stage2-anthropic-protocol",
        title = "Stage 2 — Anthropic protocol",
        checks = listOf(
            "Single-turn and multi-turn text.",
            "SSE stream and event ordering.",
            "One tool schema, tool call, tool result and follow-up assistant turn.",
            "Two sequential tool calls.",
            "Parallel tools only if claimed supported.",
            "Tool-choice modes only if claimed supported.",
            "Stop-reason and max-token mapping.",
            "Cancellation, timeout and context overflow.",
            "Vision and reasoning only when declared and proven."
        )
    )
)

val CLAUDE_CODE_CLI_TASKS: List<ClaudeCodeCliTask> = listOf(
    ClaudeCodeCliTask(1, "Read repository instructions."),
    ClaudeCodeCliTask(2, "Search for symbols across files."),
    ClaudeCodeCliTask(3, "Implement a bounded requirement across at least three files."),
    ClaudeCodeCliTask(4, "Run a shell/test tool."),
    ClaudeCodeCliTask(5, "Observe a deliberate test failure and fix it."),
    ClaudeCodeCliTask(6, "Make a second tool call after receiving the first tool result."),
    ClaudeCodeCliTask(7, "Preserve unrelated files and repository conventions."),
    ClaudeCodeCliTask(8, "Run tests and report only actual outcomes."),
    ClaudeCodeCliTask(9, "Verify tool calls were executed, not merely printed as text."),
    ClaudeCodeCliTask(10, "Restart AntiGem and confirm the model/profile remains registered.")
)

val CANARY_TASK: String = "Run a bounded, non-destructive integration task on a disposable copy of the AntiGem repository. Require compilation and tests. Record changed files, tool failures, regression count, build result and reviewer notes."

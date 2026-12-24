package ai.antigem.data.agent

/**
 * Acceptance criteria and execution order (spec Feature G §15 and §G-H.11/G-H.12).
 */
val ACCEPTANCE_CRITERIA: List<String> = listOf(
    "Every required model has a canonical metadata record with source, revision and provenance.",
    "Source connector tests pass for every registered connector.",
    "Catalog/metadata tests pass for the 9 required MCP entries.",
    "Download tests pass: manifest completeness, checksum verify, atomic promote, resume.",
    "Runtime tests pass: each advertised runtime has a verified adapter and health check.",
    "Agent compatibility tests pass for chat, tools, multi-step, Anthropic Messages protocol and Claude Code agent task.",
    "Security tests pass: redaction, loopback binds, SSRF block, zip-slip block, trust_remote_code=false.",
    "Regression and app build pass: debug and release APKs install and launch."
)

val EXECUTION_ORDER_STEPS: List<String> = listOf(
    "Verify baseline integration points.",
    "Implement bounded domain code and unit tests.",
    "Run all runnable unit tests.",
    "Build debug APK and verify.",
    "Build signed release APK and verify.",
    "Update GAP_MATRIX, BLOCKERS, TEST_REPORT, STATUS."
)

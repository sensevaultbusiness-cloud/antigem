package ai.antigem.data.agent

/**
 * Required test prompt suite (spec Feature G §7.4).
 *
 * A controlled, non-destructive sample repository is used; do not mark tests passed based only on prose.
 */
val REQUIRED_TEST_PROMPTS: List<String> = listOf(
    "Read a project tree and summarize its actual structure.",
    "Search a file and implement a small multi-file change from a precise spec.",
    "Run a unit test and diagnose a deliberately seeded failure.",
    "Call one tool, consume the result, then call a second tool based on it.",
    "Make a change without editing unrelated files.",
    "Report exact files changed and test outputs."
)

package ai.antigem.data.agent

/**
 * Maximize compatibility without fake universality (spec Feature G §G-H.8).
 *
 * Compatibility claims must be backed by tests on the exact artifact/host/runtime/adapter/template/CLI version.
 */
val COMPATIBILITY_STRATEGY_RULES: List<String> = listOf(
    "Prefer native Anthropic Messages endpoints in Ollama, llama.cpp or vLLM where available; still run per-model tests.",
    "For GGUF, use exact model tokenizer/chat-template metadata. In llama.cpp, enable Jinja when required; tool calls depend on a suitable template.",
    "For vLLM, select the documented parser for the exact model and enable auto tool choice where required.",
    "For Ollama, use its Anthropic-compatible endpoint; note that its API documentation describes a supported subset and advanced tool controls may differ.",
    "For LiteRT, do not expose chat-only models to Claude Code unless a real tool-capable bridge is implemented and certified.",
    "Allow reviewed template overrides for known template issues, then rerun the full test suite.",
    "Do not invent tool calls through regex or silently translate malformed free text.",
    "Preserve Claude Code permission controls. Model compatibility must not auto-approve dangerous shell, file deletion or external network operations."
)

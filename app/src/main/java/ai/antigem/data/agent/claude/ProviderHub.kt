package ai.antigem.data.agent.claude

/**
 * Provider Hub request (spec Feature A.1): agent route × API compatibility × preset/custom.
 *
 * The wizard collects these choices; this file holds the validation rules and the mapping to the
 * existing [ClaudeProvider] so the choices are real, not decorative.
 */
data class ProviderHubRequest(
    val agentRoute: String, // "claude" | "opencode" | "both"
    val apiCompatibility: String, // "anthropic" | "openai_chat" | "openai_responses" | "local_openai" | "litellm" | "custom"
    val presetId: String?,
    val name: String,
    val baseUrl: String?,
    val apiKey: String?,
    val model: String? = null,
    val organization: String? = null,
    val headers: Map<String, String> = emptyMap()
)

fun validateProviderHubRequest(r: ProviderHubRequest): String? {
    if (r.name.isNullOrBlank()) return "provider name is required"
    if (r.agentRoute != "claude" && r.agentRoute != "opencode" && r.agentRoute != "both") return "agent route must be claude, opencode or both"
    if (r.apiCompatibility != "anthropic" && r.apiCompatibility != "openai_chat" &&
        r.apiCompatibility != "openai_responses" && r.apiCompatibility != "local_openai" &&
        r.apiCompatibility != "litellm" && r.apiCompatibility != "custom") {
        return "api compatibility must be anthropic, openai_chat, openai_responses, local_openai, litellm or custom"
    }
    if (r.presetId == null) {
        // custom provider: endpoint is required
        if (r.baseUrl.isNullOrBlank()) return "endpoint is required for a custom provider"
    }
    return null
}

fun providerFromProviderHubRequest(r: ProviderHubRequest): ClaudeProvider? {
    if (validateProviderHubRequest(r) != null) return null
    val baseUrl = r.baseUrl?.takeIf { it.isNotBlank() }
    if (r.presetId == null && baseUrl == null) return null
    return ClaudeProvider(
        name = r.name,
        base_url = baseUrl ?: "https://api.anthropic.com",
        api_key = r.apiKey?.takeIf { it.isNotBlank() },
        headers = r.headers,
        extra_env = if (r.organization.isNullOrBlank()) emptyMap() else mapOf("ANTHROPIC_CUSTOM_ORGANIZATION" to r.organization!!)
    )
}

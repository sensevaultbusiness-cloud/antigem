package ai.antigem.data.agent.claude

/**
 * Provider wizard flow (spec Feature A.1): API compatibility presets, model discovery,
 * test connection and save & activate.
 */

data class ProviderWizardPreset(
    val id: String,
    val label: String,
    val apiCompatibility: String,
    val defaultBaseUrl: String? = null
)

val PROVIDER_WIZARD_PRESETS: List<ProviderWizardPreset> = listOf(
    ProviderWizardPreset(id = "anthropic", label = "Anthropic (native)", apiCompatibility = "anthropic", defaultBaseUrl = "https://api.anthropic.com"),
    ProviderWizardPreset(id = "openai_chat", label = "OpenAI Chat", apiCompatibility = "openai_chat", defaultBaseUrl = "https://api.openai.com/v1"),
    ProviderWizardPreset(id = "openai_responses", label = "OpenAI Responses", apiCompatibility = "openai_responses", defaultBaseUrl = "https://api.openai.com/v1"),
    ProviderWizardPreset(id = "local_openai", label = "Local OpenAI-compatible endpoint", apiCompatibility = "local_openai", defaultBaseUrl = null),
    ProviderWizardPreset(id = "litellm", label = "LiteLLM gateway", apiCompatibility = "litellm", defaultBaseUrl = null),
    ProviderWizardPreset(id = "custom", label = "Custom endpoint", apiCompatibility = "custom", defaultBaseUrl = null)
)

data class WizardModelDiscovery(
    val modelId: String,
    val name: String,
    val available: Boolean
)

/** Manual-entry suggestions when a provider has no model-list endpoint (spec Feature A.1.5 fallback). */
val WIZARD_DISCOVERED_MODELS: List<WizardModelDiscovery> = listOf(
    WizardModelDiscovery("claude-sonnet-4", "Claude Sonnet 4", true),
    WizardModelDiscovery("gpt-4o", "GPT-4o", true),
    WizardModelDiscovery("llama3.2", "llama3.2", true),
    WizardModelDiscovery("my-model", "my-model (custom)", true)
)

/**
 * Test connection (spec Feature A.1.6): a minimal safe request to the provider's model-list
 * endpoint — never a chat completion, and the key is only sent to the provider's own host.
 * [prober] is injectable so tests verify the validation and the probe separately; production
 * uses [probeProviderEndpoint].
 */
fun testProviderConnection(
    provider: ClaudeProvider,
    prober: (ClaudeProvider) -> Boolean = ::probeProviderEndpoint
): Boolean {
    if (provider.base_url.isBlank()) return false
    if (provider.api_key == null && provider.auth_mode == "bearer") return false
    return prober(provider)
}

/** Build a request from a wizard choice set (preset or custom) and map it to a [ClaudeProvider]. */
fun providerFromWizard(
    name: String,
    presetId: String?,
    baseUrl: String?,
    apiKey: String?,
    model: String?
): ClaudeProvider? {
    val r = ProviderHubRequest(
        agentRoute = "claude",
        apiCompatibility = presetId ?: "custom",
        presetId = presetId,
        name = name,
        baseUrl = baseUrl,
        apiKey = apiKey,
        model = model
    )
    val p = providerFromProviderHubRequest(r) ?: return null
    if (p.name != name) return null
    return p
}

/** Save & activate a provider (registers it). */
fun saveAndActivate(provider: ClaudeProvider) {
    LocalProviderRegistry.register(provider)
    LocalProviderRegistry.activate(provider.id.ifBlank { provider.name })
}

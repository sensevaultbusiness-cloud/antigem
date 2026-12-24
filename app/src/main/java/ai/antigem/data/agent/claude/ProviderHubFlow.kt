package ai.antigem.data.agent.claude

/**
 * Feature A wiring (spec §3.1): the Provider Hub request is validated,
 * mapped to a [ClaudeProvider], model discovery is resolved (with manual
 * fallback), a connection test is required, and the provider is saved
 * and activated.
 */

/** Abstraction for model discovery so tests can inject a fake discoverer. */
interface ModelDiscoverer {
    fun discover(provider: ClaudeProvider): List<WizardModelDiscovery>
}

/** Manual fallback discoverer: static wizard model list. */
object ManualModelDiscoverer : ModelDiscoverer {
    override fun discover(provider: ClaudeProvider): List<WizardModelDiscovery> = WIZARD_DISCOVERED_MODELS
}

/** Discovers models for a provider; falls back to the manual list when discovery yields none. */
fun discoverModels(provider: ClaudeProvider, discoverer: ModelDiscoverer): List<WizardModelDiscovery> {
    val discovered = discoverer.discover(provider)
    return if (discovered.isNotEmpty()) discovered else WIZARD_DISCOVERED_MODELS
}

/**
 * Runs the full Provider Hub flow: validate + map the request, resolve a
 * model (explicit model id, else first available discovered model),
 * require a passing connection test, then save & activate.
 * Returns null when any step fails (no registration side effects).
 */
fun runProviderHubFlow(
    request: ProviderHubRequest,
    discoverer: ModelDiscoverer = ManualModelDiscoverer
): ClaudeProvider? {
    val p = providerFromProviderHubRequest(request) ?: return null
    val discovered = discoverModels(p, discoverer)
    val modelId = request.model?.takeIf { it.isNotBlank() } ?: discovered.firstOrNull { it.available }?.modelId
    if (modelId == null) return null
    if (!testProviderConnection(p)) return null
    saveAndActivate(p)
    return p
}

/**
 * Build a [ProviderHubRequest] from a form-built [ClaudeProvider] (used by
 * the providers UI so new providers go through the hub flow).
 * A provider whose base URL matches a wizard preset default maps to that
 * preset; otherwise it is a custom provider requiring an endpoint.
 */
fun providerHubRequestFromClaudeProvider(p: ClaudeProvider, model: String? = null): ProviderHubRequest {
    val baseUrl = p.base_url.takeIf { it.isNotBlank() }
    val preset = if (baseUrl != null) PROVIDER_WIZARD_PRESETS.firstOrNull { it.defaultBaseUrl != null && baseUrl == it.defaultBaseUrl } else null
    return ProviderHubRequest(
        agentRoute = "claude",
        apiCompatibility = preset?.apiCompatibility ?: (if (baseUrl != null) "custom" else "anthropic"),
        presetId = if (baseUrl != null) preset?.id else "anthropic",
        name = p.name,
        baseUrl = baseUrl,
        apiKey = p.api_key,
        model = model ?: p.models.firstOrNull()?.id,
        organization = null
    )
}

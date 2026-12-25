package ai.antigem.data.agent.claude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderHubFlowTest {

    @Test
    fun flowRegistersAndActivatesProviderWithExplicitModel() {
        LocalProviderRegistry.detach()
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "custom",
            presetId = null,
            name = "FlowProv",
            baseUrl = "https://api.example.com/v1",
            apiKey = "k",
            model = "m1"
        )
        val p = runProviderHubFlow(r, discoverer = ManualModelDiscoverer, connectionChecker = { true })
        assertNotNull(p)
        assertEquals("FlowProv", p!!.name)
        assertNotNull(LocalProviderRegistry.get("FlowProv"))
        assertNotNull(LocalProviderRegistry.active())
    }

    @Test
    fun flowRejectsInvalidRequest() {
        val r = ProviderHubRequest(
            agentRoute = "desktop",
            apiCompatibility = "anthropic",
            presetId = "anthropic",
            name = "p",
            baseUrl = null,
            apiKey = null
        )
        assertNull(runProviderHubFlow(r))
    }

    @Test
    fun flowRejectsProviderWithoutConnectionTestPass() {
        // custom provider without base URL fails validation -> null
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "custom",
            presetId = null,
            name = "NoUrl",
            baseUrl = null,
            apiKey = null
        )
        assertNull(runProviderHubFlow(r))
    }

    @Test
    fun flowRejectsProviderWhenConnectionTestFails() {
        LocalProviderRegistry.detach()
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "custom",
            presetId = null,
            name = "Unreachable",
            baseUrl = "https://unreachable.example.com/v1",
            apiKey = "k",
            model = "m1"
        )
        assertNull(runProviderHubFlow(r, discoverer = ManualModelDiscoverer, connectionChecker = { false }))
        assertNull(LocalProviderRegistry.get("Unreachable"))
    }

    @Test
    fun flowUsesLiveDiscoveryWhenTheEndpointAnswers() {
        LocalProviderRegistry.detach()
        // a fake transport answering like a real model-list endpoint (spec Feature A.1.5)
        val discoverer = HttpModelListDiscoverer(
            url = "https://api.example.com/v1/models",
            apiKey = "k",
            transport = object : ai.antigem.data.modelhub.HttpTransport {
                override fun execute(request: ai.antigem.data.modelhub.HttpExchange) =
                    ai.antigem.data.modelhub.HttpExchangeResult(200, emptyMap(), "[{\"id\":\"live-model-1\"},{\"id\":\"live-model-2\"}]")
            }
        )
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "openai_chat",
            presetId = "openai_chat",
            name = "LiveProv",
            baseUrl = "https://api.example.com/v1",
            apiKey = "k"
        )
        val p = runProviderHubFlow(r, discoverer = discoverer, connectionChecker = { true })
        assertNotNull("the flow completes when live discovery answers and the probe passes", p)
        assertNotNull(LocalProviderRegistry.get("LiveProv"))
    }

    @Test
    fun providerHubRequestFromClaudeProviderMapsPresetDefaultUrl() {
        val p = ClaudeProvider(name = "Anthropic", base_url = "https://api.anthropic.com")
        val r = providerHubRequestFromClaudeProvider(p)
        assertEquals("anthropic", r.presetId)
        assertEquals("anthropic", r.apiCompatibility)
        assertEquals("https://api.anthropic.com", r.baseUrl)
    }

    @Test
    fun providerHubRequestFromClaudeProviderMapsCustomEndpoint() {
        val p = ClaudeProvider(name = "X", base_url = "https://x.example.com")
        val r = providerHubRequestFromClaudeProvider(p)
        assertNull(r.presetId)
        assertEquals("custom", r.apiCompatibility)
        assertEquals("https://x.example.com", r.baseUrl)
    }

    @Test
    fun providerHubRequestFromClaudeProviderKeepsModel() {
        val p = ClaudeProvider(name = "X", base_url = "https://x.example.com")
        val r = providerHubRequestFromClaudeProvider(p, model = "m9")
        assertEquals("m9", r.model)
    }

    @Test
    fun manualDiscovererFallbackIsUsedWhenDiscoveryEmpty() {
        val d = object : ModelDiscoverer {
            override fun discover(provider: ClaudeProvider): List<WizardModelDiscovery> = emptyList()
        }
        val p = ClaudeProvider(name = "p", base_url = "https://x", api_key = "k", auth_mode = "bearer")
        val discovered = discoverModels(p, d)
        assertEquals(4, discovered.size)
    }
}

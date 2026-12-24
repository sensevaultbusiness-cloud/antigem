package ai.antigem.data.agent.claude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderHubFlowTest {

    @Test
    fun flowRegistersAndActivatesProviderWithExplicitModel() {
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "custom",
            presetId = null,
            name = "FlowProv",
            baseUrl = "https://api.example.com/v1",
            apiKey = "k",
            model = "m1"
        )
        val p = runProviderHubFlow(r)
        assertNotNull(p)
        assertEquals("FlowProv", p!!.name)
        assertNotNull(LocalProviderRegistry.get("FlowProv"))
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

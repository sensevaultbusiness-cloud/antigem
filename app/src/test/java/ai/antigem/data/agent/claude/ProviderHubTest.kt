package ai.antigem.data.agent.claude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderHubTest {

    @Test
    fun presetsCoverAllAdvancedCompatibilities() {
        val ids = PROVIDER_WIZARD_PRESETS.map { it.id }
        assertEquals(
            listOf("anthropic", "openai_chat", "openai_responses", "local_openai", "litellm", "custom"),
            ids
        )
    }

    @Test
    fun validateRejectsMissingName() {
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "anthropic",
            presetId = "anthropic",
            name = "  ",
            baseUrl = null,
            apiKey = null
        )
        assertEquals("provider name is required", validateProviderHubRequest(r))
    }

    @Test
    fun validateRejectsBadAgentRoute() {
        val r = ProviderHubRequest(
            agentRoute = "desktop",
            apiCompatibility = "anthropic",
            presetId = "anthropic",
            name = "p",
            baseUrl = null,
            apiKey = null
        )
        assertEquals("agent route must be claude, opencode or both", validateProviderHubRequest(r))
    }

    @Test
    fun validateRejectsBadApiCompatibility() {
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "carrier-pigeon",
            presetId = null,
            name = "p",
            baseUrl = null,
            apiKey = null
        )
        assertEquals(
            "api compatibility must be anthropic, openai_chat, openai_responses, local_openai, litellm or custom",
            validateProviderHubRequest(r)
        )
    }

    @Test
    fun validateRejectsCustomWithoutEndpoint() {
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "custom",
            presetId = null,
            name = "p",
            baseUrl = null,
            apiKey = null
        )
        assertEquals("endpoint is required for a custom provider", validateProviderHubRequest(r))
    }

    @Test
    fun validateAcceptsValidRequest() {
        val r = ProviderHubRequest(
            agentRoute = "both",
            apiCompatibility = "local_openai",
            presetId = null,
            name = "p",
            baseUrl = "http://localhost:11434",
            apiKey = null
        )
        assertNull(validateProviderHubRequest(r))
    }

    @Test
    fun presetProviderUsesDefaultBaseUrl() {
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "anthropic",
            presetId = "anthropic",
            name = "p",
            baseUrl = null,
            apiKey = null
        )
        val p = providerFromProviderHubRequest(r)
        assertNotNull(p)
        assertEquals("https://api.anthropic.com", p!!.base_url)
    }

    @Test
    fun customProviderKeepsEndpointAndKey() {
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "custom",
            presetId = null,
            name = "p",
            baseUrl = "https://api.example.com/v1",
            apiKey = "secret",
            headers = mapOf("X-Org" to "acme")
        )
        val p = providerFromProviderHubRequest(r)
        assertNotNull(p)
        assertEquals("https://api.example.com/v1", p!!.base_url)
        assertEquals("secret", p.api_key)
        assertEquals(mapOf("X-Org" to "acme"), p.headers)
    }

    @Test
    fun organizationBecomesExtraEnv() {
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "anthropic",
            presetId = "anthropic",
            name = "p",
            baseUrl = null,
            apiKey = null,
            organization = "acme"
        )
        val p = providerFromProviderHubRequest(r)
        assertNotNull(p)
        assertEquals(mapOf("ANTHROPIC_CUSTOM_ORGANIZATION" to "acme"), p!!.extra_env)
    }

    @Test
    fun providerFromProviderHubRequestRejectsInvalid() {
        val r = ProviderHubRequest(
            agentRoute = "claude",
            apiCompatibility = "anthropic",
            presetId = null,
            name = "p",
            baseUrl = null,
            apiKey = null
        )
        assertNull(providerFromProviderHubRequest(r))
    }
}

package ai.antigem.data.agent.claude

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

class ProviderWizardFlowTest {

    @Test
    fun presetsAreSix() {
        assertEquals(6, PROVIDER_WIZARD_PRESETS.size)
    }

    @Test
    fun testConnectionRequiresBaseUrlAndKey() {
        val ok = ClaudeProvider(name = "p", base_url = "https://x", api_key = "k", auth_mode = "bearer")
        assertTrue(testProviderConnection(ok, prober = { true }))
        val noUrl = ClaudeProvider(name = "p", base_url = "", api_key = "k")
        assertFalse(testProviderConnection(noUrl, prober = { true }))
        val noKey = ClaudeProvider(name = "p", base_url = "https://x", api_key = null, auth_mode = "bearer")
        assertFalse(testProviderConnection(noKey, prober = { true }))
        // the connection test itself decides reachability: a failed probe fails the test
        assertFalse(testProviderConnection(ok, prober = { false }))
    }

    @Test
    fun probeProviderEndpointMakesARealMinimalRequest() {
        var sawAuthHeader: String? = null
        var answerWith = 200
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            sawAuthHeader = exchange.requestHeaders.getFirst("Authorization")
            exchange.sendResponseHeaders(answerWith, if (answerWith == 200) 2 else -1)
            if (answerWith == 200) exchange.responseBody.use { it.write("[]".toByteArray()) } else exchange.close()
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val reachable = ClaudeProvider(name = "p", base_url = base, api_key = "k", auth_mode = "bearer")
            answerWith = 200
            assertTrue(probeProviderEndpoint(reachable))
            assertEquals("Bearer k", sawAuthHeader)

            // a 401 endpoint (bad key) is not a passing connection test
            answerWith = 401
            assertFalse(probeProviderEndpoint(reachable))
        } finally {
            server.stop(0)
        }
        // a refused connection (server stopped) is not a passing connection test
        assertFalse(probeProviderEndpoint(ClaudeProvider(name = "p", base_url = "http://127.0.0.1:${server.address.port}", api_key = "k", auth_mode = "bearer")))
    }

    @Test
    fun providerFromWizardWithPreset() {
        val p = providerFromWizard("MyProv", "anthropic", null, null, null)
        assertNotNull(p)
        assertEquals("https://api.anthropic.com", p!!.base_url)
        assertNull(p.api_key)
    }

    @Test
    fun providerFromWizardInvalidReturnsNull() {
        assertNull(providerFromWizard("", "anthropic", null, null, null))
    }

    @Test
    fun saveAndActivateRegisters() {
        LocalProviderRegistry.detach()
        val p = providerFromWizard("RegProv", "anthropic", null, null, null)!!
        saveAndActivate(p)
        assertNotNull(LocalProviderRegistry.get("RegProv"))
    }
}

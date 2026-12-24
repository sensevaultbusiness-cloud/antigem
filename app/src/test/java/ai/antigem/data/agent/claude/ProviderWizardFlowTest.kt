package ai.antigem.data.agent.claude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderWizardFlowTest {

    @Test
    fun presetsAreSix() {
        assertEquals(6, PROVIDER_WIZARD_PRESETS.size)
    }

    @Test
    fun testConnectionRequiresBaseUrlAndKey() {
        val ok = ClaudeProvider(name = "p", base_url = "https://x", api_key = "k", auth_mode = "bearer")
        assertTrue(testProviderConnection(ok))
        val noUrl = ClaudeProvider(name = "p", base_url = "", api_key = "k")
        assertFalse(testProviderConnection(noUrl))
        val noKey = ClaudeProvider(name = "p", base_url = "https://x", api_key = null, auth_mode = "bearer")
        assertFalse(testProviderConnection(noKey))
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
        val p = providerFromWizard("RegProv", "anthropic", null, null, null)!!
        saveAndActivate(p)
        assertNotNull(LocalProviderRegistry.get("RegProv"))
    }
}

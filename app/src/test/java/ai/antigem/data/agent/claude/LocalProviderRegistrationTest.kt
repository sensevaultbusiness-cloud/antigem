package ai.antigem.data.agent.claude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LocalProviderRegistrationTest {

    @Test
    fun registerGetActivate() {
        LocalProviderRegistry.detach()
        val p = ClaudeProvider(id = "p1", name = "p1", base_url = "https://x")
        LocalProviderRegistry.register(p)
        assertEquals(p, LocalProviderRegistry.get("p1"))
        assertTrue(LocalProviderRegistry.activate("p1"))
        assertNull(LocalProviderRegistry.get("missing"))
        LocalProviderRegistry.deactivate("p1")
        assertNull(LocalProviderRegistry.get("p1"))
    }

    @Test
    fun activateOfUnknownProviderFails() {
        LocalProviderRegistry.detach()
        assertFalse(LocalProviderRegistry.activate("never-registered"))
    }

    @Test
    fun registryPersistsAcrossReattach() {
        LocalProviderRegistry.detach()
        val f = File.createTempFile("hub-providers", ".json")
        LocalProviderRegistry.attach(f)
        LocalProviderRegistry.register(ClaudeProvider(id = "p9", name = "p9", base_url = "https://x"))
        assertTrue(LocalProviderRegistry.activate("p9"))
        // simulate an app restart: reattaching loads the persisted registry (companion Flow 1 step 6)
        LocalProviderRegistry.attach(f)
        assertNotNull(LocalProviderRegistry.get("p9"))
        assertEquals("p9", LocalProviderRegistry.activeProviderId())
        assertNotNull(LocalProviderRegistry.active())
        // removal persists too
        LocalProviderRegistry.deactivate("p9")
        LocalProviderRegistry.attach(f)
        assertNull(LocalProviderRegistry.get("p9"))
    }
}

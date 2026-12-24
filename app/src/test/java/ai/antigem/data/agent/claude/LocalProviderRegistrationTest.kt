package ai.antigem.data.agent.claude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalProviderRegistrationTest {

    @Test
    fun registerGetActivate() {
        val p = ClaudeProvider(id = "p1", name = "p1", base_url = "https://x")
        LocalProviderRegistry.register(p)
        assertEquals(p, LocalProviderRegistry.get("p1"))
        assertTrue(LocalProviderRegistry.activate("p1"))
        assertNull(LocalProviderRegistry.get("missing"))
        LocalProviderRegistry.deactivate("p1")
        assertNull(LocalProviderRegistry.get("p1"))
    }
}

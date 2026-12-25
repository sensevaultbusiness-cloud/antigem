package ai.antigem.data.agent.claude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LocalProviderRegistrationTest {

    @org.junit.Before
    fun setUp() {
        LocalProviderRegistry.detach()
        // the vault is a process-wide object shared by every test class
        ai.antigem.data.security.CredentialVault.clear()
    }

    @org.junit.After
    fun tearDown() {
        LocalProviderRegistry.detach()
        ai.antigem.data.security.CredentialVault.clear()
    }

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

    @Test
    fun persistedFileHoldsNoPlaintextApiKey() {
        LocalProviderRegistry.detach()
        val f = File.createTempFile("hub-providers", ".json")
        LocalProviderRegistry.attach(f)
        LocalProviderRegistry.register(ClaudeProvider(id = "vp1", name = "VP", base_url = "https://x", api_key = "super-secret-key"))
        val text = f.readText()
        assertFalse("the persisted file must not hold the plaintext key", text.contains("super-secret-key"))
        assertTrue("the key must be stored as a vault reference", text.contains("vault:"))
    }

    @Test
    fun apiKeyRoundTripsThroughTheVault() {
        LocalProviderRegistry.detach()
        val f = File.createTempFile("hub-providers", ".json")
        LocalProviderRegistry.attach(f)
        LocalProviderRegistry.register(ClaudeProvider(id = "vp2", name = "VP", base_url = "https://x", api_key = "round-trip-key"))
        // restart: reattach and the key is decryptable again
        LocalProviderRegistry.attach(f)
        assertEquals("round-trip-key", LocalProviderRegistry.get("vp2")?.api_key)
    }

    @Test
    fun legacyPlaintextFileIsMigratedOnce() {
        LocalProviderRegistry.detach()
        val f = File.createTempFile("hub-providers", ".json")
        f.writeText(
            """{"providers":[{"id":"vp3","name":"VP","base_url":"https://x","api_key":"legacy-plain-key"}],"activeId":"vp3"}"""
        )
        LocalProviderRegistry.attach(f)
        // the migration moved the key into the vault and rewrote the file
        assertEquals("legacy-plain-key", LocalProviderRegistry.get("vp3")?.api_key)
        assertEquals("vp3", LocalProviderRegistry.activeProviderId())
        val text = f.readText()
        assertFalse("the plaintext key must be gone after migration", text.contains("legacy-plain-key"))
        assertTrue(text.contains("vault:"))
    }

    @Test
    fun legacyLineFileIsImportedIntoTheVault() {
        LocalProviderRegistry.detach()
        val f = File.createTempFile("hub-providers", ".json")
        f.writeText("vp4=line-format-secret\nvp5=other-secret\n")
        LocalProviderRegistry.attach(f)
        // the vault's one-time migration imported the secrets and removed the plaintext file
        assertEquals("line-format-secret", ai.antigem.data.security.CredentialVault.load("vp4"))
        assertEquals("other-secret", ai.antigem.data.security.CredentialVault.load("vp5"))
        assertFalse(f.exists())
    }
}

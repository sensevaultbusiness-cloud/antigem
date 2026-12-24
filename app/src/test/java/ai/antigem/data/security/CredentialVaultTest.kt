package ai.antigem.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CredentialVaultTest {

    @Test
    fun encryptDecryptRoundTrip() {
        val v = CredentialVault
        val c = v.encrypt("secret-123")
        assertEquals("secret-123", v.decrypt(c))
    }

    @Test
    fun decryptInvalidReturnsNull() {
        assertNull(CredentialVault.decrypt("not-base64!!!"))
    }

    @Test
    fun storeAndLoad() {
        CredentialVault.store("github-token", "tok")
        assertEquals("tok", CredentialVault.load("github-token"))
        assertEquals(setOf("github-token"), CredentialVault.keys())
    }

    @Test
    fun migrateLegacyFileMovesSecrets() {
        val f = java.io.File.createTempFile("legacy", ".json")
        f.writeText("github-token=abc\nother=x\n")
        CredentialVault.migrateLegacyFile(f.absolutePath)
        assertEquals("abc", CredentialVault.load("github-token"))
        assertEquals("x", CredentialVault.load("other"))
        assertEquals(false, f.exists())
    }
}

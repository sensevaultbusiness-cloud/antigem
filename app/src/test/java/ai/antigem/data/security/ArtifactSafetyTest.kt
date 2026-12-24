package ai.antigem.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtifactSafetyTest {

    @Test
    fun onlyHttpsAllowed() {
        assertTrue(ArtifactSafety.isAllowedHttpUrl("https://example.com/a"))
        assertFalse(ArtifactSafety.isAllowedHttpUrl("http://example.com/a"))
        assertFalse(ArtifactSafety.isAllowedHttpUrl(null))
    }

    @Test
    fun ssrfBlocked() {
        assertTrue(ArtifactSafety.isBlockedSsrfUrl("http://localhost/x"))
        assertTrue(ArtifactSafety.isBlockedSsrfUrl("https://127.0.0.1/x"))
        assertTrue(ArtifactSafety.isBlockedSsrfUrl("https://10.0.0.1/x"))
        assertTrue(ArtifactSafety.isBlockedSsrfUrl("https://192.168.1.1/x"))
        assertTrue(ArtifactSafety.isBlockedSsrfUrl("https://metadata.google.internal/x"))
        assertFalse(ArtifactSafety.isBlockedSsrfUrl("https://example.com/x"))
    }

    @Test
    fun pathTraversalBlocked() {
        assertNull(ArtifactSafety.normalizeArtifactPath("../evil"))
        assertNull(ArtifactSafety.normalizeArtifactPath("/abs/path"))
        assertEquals("a/b/c.txt", ArtifactSafety.normalizeArtifactPath("a/b/c.txt"))
    }

    @Test
    fun zipSlipBlocked() {
        assertFalse(ArtifactSafety.isZipSlipSafe(listOf("ok.txt", "../evil")))
    }

    @Test
    fun checksumVerification() {
        assertNull(ArtifactSafety.verifyChecksum(null, "abc"))
        assertTrue(ArtifactSafety.verifyChecksum("ABC", "abc")!!)
        assertFalse(ArtifactSafety.verifyChecksum("ABC", "xyz")!!)
    }
}

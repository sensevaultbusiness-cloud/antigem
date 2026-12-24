package ai.antigem.data.installer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallEngineTest {

    private val engine = InMemoryInstallEngine(digestOf = { "sha256:abc" })

    @Test
    fun installWithMatchingDigestIsInstalled() {
        val r = engine.install("pkg-1", "/data/pkg-1", "sha256:abc")
        assertEquals("INSTALLED", r.status)
        assertEquals("/data/pkg-1", r.finalPath)
        assertNull(r.error)
    }

    @Test
    fun installWithWrongDigestFailsClosed() {
        val r = engine.install("pkg-2", "/data/pkg-2", "sha256:wrong")
        assertEquals("FAILED", r.status)
        assertNull(r.finalPath)
        assertNotNull(r.error)
    }

    @Test
    fun installIsIdempotent() {
        val first = engine.install("pkg-3", "/data/pkg-3", "sha256:abc")
        val second = engine.install("pkg-3", "/data/pkg-3", "sha256:abc")
        assertEquals(first, second)
    }

    @Test
    fun installWithoutExpectedDigestSucceeds() {
        val e = InMemoryInstallEngine(digestOf = { null })
        val r = e.install("pkg-4", "/data/pkg-4", null)
        assertEquals("INSTALLED", r.status)
        assertEquals("/data/pkg-4", r.finalPath)
    }

    @Test
    fun missingDigestProviderFailsClosedWhenExpectedProvided() {
        val e = InMemoryInstallEngine(digestOf = { null })
        val r = e.install("pkg-5", "/data/pkg-5", "sha256:abc")
        assertEquals("FAILED", r.status)
        assertNull(r.finalPath)
    }
}

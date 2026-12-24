package ai.antigem.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GatewayManifestTest {

    @Test
    fun resolveEntry() {
        val e = resolveGatewayEntry("local-default")
        assertNotNull(e)
        assertEquals("local/default.yaml", e!!.configPath)
    }

    @Test
    fun unknownEntryIsNull() {
        assertNull(resolveGatewayEntry("nope"))
    }

    @Test
    fun remoteAlternative() {
        val e = remoteGatewayAlternative("local-ultra")
        assertNotNull(e)
        assertNotNull(e!!.remoteUrl)
    }
}

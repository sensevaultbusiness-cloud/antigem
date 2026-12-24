package ai.antigem.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeServerSecurityTest {

    @Test
    fun loopbackBindDetected() {
        assertTrue(RuntimeServerSecurity.isLoopbackBind("http://127.0.0.1:8080/v1"))
        assertTrue(RuntimeServerSecurity.isLoopbackBind("http://localhost:8080/v1"))
        assertFalse(RuntimeServerSecurity.isLoopbackBind("http://0.0.0.0:8080/v1"))
        assertFalse(RuntimeServerSecurity.isLoopbackBind(null))
    }

    @Test
    fun authTokenIsHexAndLong() {
        val t = RuntimeServerSecurity.generateLocalAuthToken()
        assertEquals(64, t.length)
        assertTrue(t.matches(Regex("[0-9a-f]+")))
    }
}

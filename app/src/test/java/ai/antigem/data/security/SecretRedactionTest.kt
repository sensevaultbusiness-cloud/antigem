package ai.antigem.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretRedactionTest {

    @Test
    fun redactAuthorizationBearer() {
        val out = SecretRedaction.redact("Authorization: Bearer abc.def")
        assertTrue(out.contains("[redacted]"))
        assertFalse(out.contains("abc.def"))
    }

    @Test
    fun redactApiKey() {
        val out = SecretRedaction.redact("api_key: xyz")
        assertTrue(out.contains("[redacted]"))
        assertFalse(out.contains("xyz"))
    }

    @Test
    fun redactCookie() {
        val out = SecretRedaction.redact("cookie: session=abc123")
        assertTrue(out.contains("[redacted]"))
        assertFalse(out.contains("abc123"))
    }

    @Test
    fun redactCode() {
        val out = SecretRedaction.redact("code=5")
        assertTrue(out.contains("[redacted]"))
    }

    @Test
    fun redactUrlRedactsTokenParams() {
        val url = "https://x.com/m?token=abc&code=5"
        val out = SecretRedaction.redactUrl(url)
        assertTrue(out.contains("token=***"))
        assertTrue(out.contains("code=***"))
        assertFalse(out.contains("abc"))
    }
}

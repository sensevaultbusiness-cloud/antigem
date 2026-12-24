package ai.antigem.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAuditTest {

    @Test
    fun recordsAndClears() {
        SecurityAudit.record("test", "detail")
        assertEquals(1, SecurityAudit.all().size)
        SecurityAudit.clear()
        assertEquals(0, SecurityAudit.all().size)
    }
}

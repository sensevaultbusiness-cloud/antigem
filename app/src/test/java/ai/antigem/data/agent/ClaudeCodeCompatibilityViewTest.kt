package ai.antigem.data.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ClaudeCodeCompatibilityViewTest {

    @Test
    fun defaultViewIsNotTested() {
        val v = DEFAULT_CLAUDE_CODE_COMPATIBILITY_VIEWS.first()
        assertEquals("Not tested", v.claudeCodeStatus)
        assertFalse(v.streaming)
        assertFalse(v.vision)
        assertFalse(v.reasoning)
        assertFalse(v.parallelToolCalling)
    }
}

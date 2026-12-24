package ai.antigem.data.agent

import org.junit.Assert.assertEquals
import org.junit.Test

class RequiredTestPromptsTest {

    @Test
    fun sixPromptsAreDeclared() {
        assertEquals(6, REQUIRED_TEST_PROMPTS.size)
    }
}

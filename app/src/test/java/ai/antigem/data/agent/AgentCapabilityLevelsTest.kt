package ai.antigem.data.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentCapabilityLevelsTest {

    @Test
    fun allEightLevelsAreDeclared() {
        assertEquals(8, AGENT_CAPABILITY_LEVELS.size)
    }

    @Test
    fun requiredLevelsArePresent() {
        assertTrue(AGENT_CAPABILITY_LEVELS.contains(AgentCapabilityLevel.TOOL_CALL_MULTI_STEP))
        assertTrue(AGENT_CAPABILITY_LEVELS.contains(AgentCapabilityLevel.CLAUDE_CODE_AGENT_VERIFIED))
        assertTrue(AGENT_CAPABILITY_LEVELS.contains(AgentCapabilityLevel.OPENCODE_AGENT_VERIFIED))
    }
}

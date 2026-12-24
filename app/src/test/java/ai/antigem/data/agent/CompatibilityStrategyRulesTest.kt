package ai.antigem.data.agent

import org.junit.Assert.assertEquals
import org.junit.Test

class CompatibilityStrategyRulesTest {

    @Test
    fun eightRules() {
        assertEquals(8, COMPATIBILITY_STRATEGY_RULES.size)
    }
}

package ai.antigem.data.agent

import org.junit.Assert.assertEquals
import org.junit.Test

class AntiGemDeliverableCriteriaTest {

    @Test
    fun sixAcceptanceCriteria() {
        assertEquals(6, ACCEPTANCE_CRITERIA.size)
    }

    @Test
    fun sixExecutionOrderSteps() {
        assertEquals(6, EXECUTION_ORDER_STEPS.size)
    }
}

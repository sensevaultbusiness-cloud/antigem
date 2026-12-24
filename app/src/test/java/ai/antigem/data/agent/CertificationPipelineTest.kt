package ai.antigem.data.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CertificationPipelineTest {

    @Test
    fun twoMandatoryStages() {
        assertEquals(2, CERTIFICATION_STAGES.size)
    }

    @Test
    fun stageChecksAreConcrete() {
        val stage1 = CERTIFICATION_STAGES.first { it.id == "stage1-artifact-runtime" }
        assertEquals(6, stage1.checks.size)
        val stage2 = CERTIFICATION_STAGES.first { it.id == "stage2-anthropic-protocol" }
        assertEquals(9, stage2.checks.size)
    }

    @Test
    fun claudeCodeCliTaskListHasTenSteps() {
        assertEquals(10, CLAUDE_CODE_CLI_TASKS.size)
    }

    @Test
    fun canaryTaskIsDeclared() {
        assertTrue(CANARY_TASK.contains("disposable copy"))
    }
}

package ai.antigem.data.engineering

import ai.antigem.data.engineering.link.EgmPhaseReviewOps
import ai.antigem.data.engineering.link.PhaseTaskLink
import ai.antigem.data.engineering.model.EgmPhaseReview
import ai.antigem.data.engineering.model.EngineeringPhase
import ai.antigem.data.engineering.model.EngineeringRun
import ai.antigem.data.engineering.model.EngineeringRunDocument
import ai.antigem.data.engineering.model.PhaseStatus
import ai.antigem.data.engineering.runner.PhaseCoordinator
import ai.antigem.data.teams.TaskStatus
import ai.antigem.data.teams.TeamTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P09 acceptance (spec P09): each Engineering phase can link to a Team task; the task genuinely
 * satisfies the phase only when it is done; an EGM review report attaches to the phase; a failed
 * EGM review does not pass the phase; the dependency graph waits for genuine completion.
 */
class PhaseTaskLinkTest {

    private fun task(id: String, status: String) = TeamTask(
        id = id, num = 1, title = "T $id", brief = "brief", owner = "user", requester = "user",
        rootId = "root", status = status)

    private fun phase(id: String, order: Int, dependencies: List<String> = emptyList(), status: String = PhaseStatus.PENDING) =
        EngineeringPhase(phaseId = id, order = order, dependencies = dependencies, status = status)

    private fun runDoc(vararg phases: EngineeringPhase): EngineeringRunDocument {
        val run = EngineeringRun(runId = "r1", projectId = "p1")
        return EngineeringRunDocument(run = run, phases = phases.toList())
    }

    @Test fun linkIsIdempotentAndAppends() {
        val p = phase("P1", 1)
        val p1 = PhaseTaskLink.link(p, "T1")
        val p2 = PhaseTaskLink.link(p1, "T1")
        val p3 = PhaseTaskLink.link(p2, "T2")
        assertEquals(listOf("T1"), p1.teamTaskIds)
        assertEquals(listOf("T1"), p2.teamTaskIds) // idempotent: same scope merged
        assertEquals(listOf("T1", "T2"), p3.teamTaskIds)
    }

    @Test fun linkedTasksResolvesIdsAndIgnoresUnknown() {
        val tasks = listOf(task("T1", TaskStatus.DONE), task("T2", TaskStatus.FAILED))
        val p = phase("P1", 1).copy(teamTaskIds = listOf("T1", "T9"))
        val linked = PhaseTaskLink.linkedTasks(tasks, p)
        assertEquals(listOf("T1"), linked.map { it.id })
    }

    @Test fun taskSatisfiesPhaseOnlyWhenDone() {
        assertTrue(PhaseTaskLink.taskSatisfiesPhase(task("T1", TaskStatus.DONE)))
        assertFalse(PhaseTaskLink.taskSatisfiesPhase(task("T1", TaskStatus.FAILED)))
        assertFalse(PhaseTaskLink.taskSatisfiesPhase(task("T1", TaskStatus.WAITING)))
        assertFalse(PhaseTaskLink.taskSatisfiesPhase(task("T1", TaskStatus.TODO)))
    }

    @Test fun tasksSatisfyPhaseRequiresAllLinkedDone() {
        val tasks = listOf(task("T1", TaskStatus.DONE), task("T2", TaskStatus.FAILED))
        val p = phase("P1", 1).copy(teamTaskIds = listOf("T1", "T2"))
        assertFalse(PhaseTaskLink.tasksSatisfyPhase(p, tasks))
        val ok = phase("P1", 1).copy(teamTaskIds = listOf("T1"))
        assertTrue(PhaseTaskLink.tasksSatisfyPhase(ok, tasks))
    }

    @Test fun recordAttachesReviewToPhase() {
        val doc = runDoc(phase("P1", 1))
        val review = EgmPhaseReview(phaseId = "P1", reviewer = "egm-zoom", passed = true,
            reportRef = "egm/P1-review.md")
        val next = EgmPhaseReviewOps.record(doc, review).getOrThrow()
        assertEquals("egm/P1-review.md", next.phases.single().reportArtifactRef)
        assertEquals(listOf(review), next.egmReviews)
        assertEquals(review, EgmPhaseReviewOps.reviewOf(next, "P1"))
    }

    @Test fun recordUnknownPhaseFails() {
        val doc = runDoc(phase("P1", 1))
        val r = EgmPhaseReview(phaseId = "P9", reviewer = "egm-zoom", passed = true)
        val res = EgmPhaseReviewOps.record(doc, r)
        assertTrue(res.isFailure)
        assertNull(EgmPhaseReviewOps.reviewOf(doc, "P9"))
    }

    @Test fun failedReviewBlocksPhase() {
        val doc = runDoc(phase("P1", 1))
        val bad = EgmPhaseReview(phaseId = "P1", reviewer = "egm-zoom", passed = false,
            reportRef = "egm/P1-review.md")
        val next = EgmPhaseReviewOps.record(doc, bad).getOrThrow()
        assertTrue(EgmPhaseReviewOps.blocksPhase(next, "P1"))
        val good = EgmPhaseReview(phaseId = "P1", reviewer = "egm-zoom", passed = true)
        val next2 = EgmPhaseReviewOps.record(next, good).getOrThrow()
        // the latest review for the phase is the good one, so the phase is not blocked anymore
        assertTrue(EgmPhaseReviewOps.reviewOf(next2, "P1")!!.passed)
        assertFalse(EgmPhaseReviewOps.blocksPhase(next2, "P1"))
    }

    @Test fun dependencyGraphWaitsForGenuineCompletion() {
        val a = phase("A", 1)
        val b = phase("B", 2, dependencies = listOf("A"))
        val c = phase("C", 3, dependencies = listOf("A"))
        val ready = PhaseCoordinator.readyPhases(listOf(a, b, c))
        assertEquals(listOf("A"), ready.map { it.phaseId }) // B/C wait for A genuinely completed
        val aDone = a.copy(status = PhaseStatus.COMPLETED)
        val ready2 = PhaseCoordinator.readyPhases(listOf(aDone, b, c))
        // A is already completed (not PENDING), so only B and C become ready
        assertEquals(listOf("B", "C"), ready2.map { it.phaseId })
    }
}

package ai.antigem.data.teams

import ai.antigem.data.teams.tasks.ACCEPTED_WITH_ISSUES_NOTE
import ai.antigem.data.teams.tasks.MAX_REWORK
import ai.antigem.data.teams.tasks.ReviewOutcome
import ai.antigem.data.teams.tasks.criteriaVerified
import ai.antigem.data.teams.tasks.decideReview
import ai.antigem.data.teams.tasks.parseReviewVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The review-gate regression tests required by spec §53.3: no false PASS, no false DONE, no growth signal from a
 * failed reviewer, rework exhaustion parks for the user, and acceptance is its own record — never a reviewer pass.
 * Pure tests over the real [decideReview]/[parseReviewVerdict] gate (TaskEngine applies these decisions; the stateful
 * apply path runs in the app suite; the user-facing status words are already covered by TeamsPhase3Test).
 */
class ReviewGateTest {
    private fun task(rework: Int = 0, doneWhen: String? = null, evidence: String = "", status: String = TaskStatus.REVIEW) =
        TeamTask(id = "k_1", num = 1, title = "t", brief = "b", doneWhen = doneWhen, owner = "m_o", requester = "user",
            rootId = "k_1", depth = 0, status = status, evidence = evidence, rework = rework)

    // 1. out.status != done → NEEDS_YOU, never DONE (spec §53.3.1)
    @Test fun failedReviewerTurnNeverSettles() {
        listOf("failed", "timeout", "stopped").forEach { status ->
            val d = decideReview(task(), parseReviewVerdict(status, "whatever", "engine died"))
            assertEquals("turn $status", TaskStatus.NEEDS_YOU, d.status)
            assertFalse("turn $status", d.settleAsDone)
            assertNull("turn $status", d.growthSignal) // no review signal from a failed turn
        }
    }

    // 2. done + blank output → NEEDS_YOU (spec §53.3.2)
    @Test fun blankReviewerAnswerIsNotAccepted() {
        listOf("", "   ", "\n").forEach { blank ->
            val o = parseReviewVerdict("done", blank, null)
            assertTrue(o is ReviewOutcome.Invalid)
            val d = decideReview(task(), o)
            assertEquals(TaskStatus.NEEDS_YOU, d.status)
            assertFalse(d.settleAsDone)
        }
    }

    // 3. "PASS (the reviewer could not check: …)" → invalid, not pass (spec §53.3.3)
    @Test fun couldNotCheckPrefixIsNeverAPass() {
        val o = parseReviewVerdict("done", "PASS (the reviewer could not check: no file access)", null)
        assertTrue(o is ReviewOutcome.Invalid)
        val d = decideReview(task(), o)
        assertEquals(TaskStatus.NEEDS_YOU, d.status)
        assertFalse(d.settleAsDone)
        assertNull(d.growthSignal)
    }

    // 4. "PASS" from a valid reviewer completion with the required evidence → DONE (spec §53.3.4)
    @Test fun exactPassWithEvidenceSettles() {
        val o = parseReviewVerdict("done", "PASS", null)
        assertTrue(o is ReviewOutcome.Pass)
        val t = task(doneWhen = "tests pass", evidence = "2 commands, 1 file changed")
        assertTrue(criteriaVerified(t))
        val d = decideReview(t, o)
        assertEquals(TaskStatus.DONE, d.status)
        assertTrue(d.settleAsDone)
        assertEquals(true, d.growthSignal)
        // decorated exact PASS is still an exact PASS: the prompt says "Answer PASS alone"
        listOf("PASS.", "  pass  ", "# PASS", "*PASS").forEach {
            assertTrue("normalization of \"$it\"", parseReviewVerdict("done", it, null) is ReviewOutcome.Pass)
        }
    }

    // 5. "PASS" with an unmet acceptance criterion → not DONE (spec §53.3.5): the task declared a
    // 'done when' but the app saw no commands or file changes — insufficient evidence is not a pass.
    @Test fun passWithoutAcceptanceEvidenceDoesNotSettle() {
        val t = task(doneWhen = "tests pass", evidence = "") // the app saw nothing
        assertFalse(criteriaVerified(t))
        val d = decideReview(t, parseReviewVerdict("done", "PASS", null))
        assertEquals(TaskStatus.NEEDS_YOU, d.status)
        assertFalse(d.settleAsDone)
        assertEquals("insufficient-evidence", d.reason)
        // a task without a declared 'done when' has no machine-checkable criterion: the reviewer decides
        assertTrue(criteriaVerified(task(doneWhen = null, evidence = "")))
    }

    // 6. ISSUES while rework remains → back to the owner, rework +1 exactly (spec §53.3.6)
    @Test fun issuesReopenToOwnerOncePerRound() {
        (0 until MAX_REWORK).forEach { rework ->
            val d = decideReview(task(rework = rework), parseReviewVerdict("done", "ISSUES: fix the crash", null))
            assertEquals(TaskStatus.DOING, d.status)
            assertEquals(1, d.reworkDelta)
            assertFalse(d.settleAsDone)
            assertEquals(false, d.growthSignal)
            assertNotNull(d.ownerLetter)
        }
        // "ISSUES" without the colon is still an issues verdict
        assertTrue(parseReviewVerdict("done", "ISSUES\n- crash", null) is ReviewOutcome.Issues)
    }

    // 7. ISSUES at MAX_REWORK → NEEDS_YOU, not settled, dependents stay blocked (spec §53.3.7)
    @Test fun reworkExhaustionParksForTheUser() {
        val d = decideReview(task(rework = MAX_REWORK), parseReviewVerdict("done", "ISSUES: still broken", null))
        assertEquals(TaskStatus.NEEDS_YOU, d.status)
        assertFalse(d.settleAsDone)
        assertEquals(0, d.reworkDelta) // the budget is used: no further automatic rework
        assertNotNull(d.question)
        // NEEDS_YOU is not in SETTLED, so a task that needed this one stays blocked (dispatchIfReady waits for DONE)
        assertFalse(TaskStatus.NEEDS_YOU in TaskStatus.SETTLED)
        assertFalse(task(status = TaskStatus.NEEDS_YOU).settled)
    }

    // 8. explicit user acceptance → its own record, never rewritten to a reviewer pass (spec §53.3.8)
    @Test fun acceptanceIsNotAReviewerPass() {
        // acceptance does not flow through the review gate at all: no decision reason produces it, and its note
        // is deliberately distinct from the pass note
        val reasons = listOf("pass", "issues", "rework-exhausted", "review-unavailable", "review-invalid", "insufficient-evidence")
        val d = decideReview(task(), parseReviewVerdict("done", "PASS", null))
        assertTrue(d.reason in reasons)
        assertNotEquals("reviewed by someone: pass", ACCEPTED_WITH_ISSUES_NOTE)
        assertTrue(ACCEPTED_WITH_ISSUES_NOTE.contains("not a reviewer pass"))
    }

    // 9. reviewer exception/timeout/interruption → never pass, and the card says a safe retry exists (spec §53.3.9)
    @Test fun reviewerFailurePreservedWithRetryPath() {
        val o = parseReviewVerdict("timeout", "", "no progress for 20 minutes")
        assertTrue(o is ReviewOutcome.Unavailable)
        val d = decideReview(task(), o)
        assertEquals(TaskStatus.NEEDS_YOU, d.status)
        assertFalse(d.settleAsDone)
        assertNull(d.growthSignal) // no growth signal from a failure (§53.2)
        assertTrue(d.question!!.contains("retry", ignoreCase = true))
    }

    // 10. review pending across restart: the state the engine persists is complete, bounded and does not settle (spec §53.3.10)
    @Test fun pendingReviewStateIsDurableAndBounded() {
        val huge = "ISSUES: " + "x".repeat(50_000)
        val d = decideReview(task(rework = MAX_REWORK), parseReviewVerdict("done", huge, null))
        assertEquals(TaskStatus.NEEDS_YOU, d.status)
        assertNotNull(d.question)
        assertTrue("question fits the persisted 2_000-char field", d.question!!.length <= 2_000)
        assertFalse(d.settleAsDone) // nothing settles until a pass (or the user) settles it
        // an interrupted review may simply be re-run: a later genuine PASS on the same task still settles it
        val later = decideReview(task(rework = MAX_REWORK), parseReviewVerdict("done", "PASS", null))
        // (with evidence, per test 4; here doneWhen is null so the reviewer decides)
        assertEquals(TaskStatus.DONE, later.status)
    }

    // 11. Growth.onReview only for valid reviewer outcomes (spec §53.3.11)
    @Test fun growthSignalOnlyForValidOutcomes() {
        // valid outcomes → a signal (true for pass, false for issues)…
        assertEquals(true, decideReview(task(doneWhen = null), ReviewOutcome.Pass("PASS")).growthSignal)
        assertEquals(false, decideReview(task(), ReviewOutcome.Issues("fix it")).growthSignal)
        // …failed, timed-out, stopped and invalid reviewer turns → no signal at all
        assertNull(decideReview(task(), ReviewOutcome.Unavailable("timeout", null)).growthSignal)
        assertNull(decideReview(task(), ReviewOutcome.Invalid("", "empty response")).growthSignal)
    }

    // 12. existing Teams flows and settled records stay backward compatible (spec §53.3.12)
    @Test fun existingSettlementAndStatusesUnchanged() {
        // SETTLED is exactly DONE/FAILED/CANCELLED (NEEDS_YOU stays out of it)
        assertEquals(setOf(TaskStatus.DONE, TaskStatus.FAILED, TaskStatus.CANCELLED), TaskStatus.SETTLED)
        // already-settled records keep their meaning
        listOf(TaskStatus.DONE, TaskStatus.FAILED, TaskStatus.CANCELLED).forEach { s ->
            assertTrue(task(status = s).settled)
        }
        // the old synthetic string can never pass through the new gate
        assertTrue(parseReviewVerdict("done", "PASS (the reviewer could not check: x)", null) !is ReviewOutcome.Pass)
        // a genuine verdict that always passed still passes
        assertTrue(parseReviewVerdict("done", "PASS", null) is ReviewOutcome.Pass)
    }
}

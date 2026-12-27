package ai.antigem.data.engineering

import ai.antigem.data.engineering.ledger.RequirementLedger
import ai.antigem.data.engineering.model.EngineeringPhase
import ai.antigem.data.engineering.model.EngineeringRun
import ai.antigem.data.engineering.model.EngineeringRunDocument
import ai.antigem.data.engineering.model.EvidenceLevel
import ai.antigem.data.engineering.model.PhaseStatus
import ai.antigem.data.engineering.model.RequirementRecord
import ai.antigem.data.engineering.model.RequirementStatus
import ai.antigem.data.engineering.model.RunStatus
import ai.antigem.data.engineering.runner.EngineeringRunController
import ai.antigem.data.engineering.runner.EngineeringStateMachine
import ai.antigem.data.engineering.runner.PhaseCoordinator
import ai.antigem.data.engineering.runner.RunRecoveryCoordinator
import ai.antigem.data.engineering.runner.SupervisorPolicyEngine
import ai.antigem.data.engineering.store.EngineeringStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * P07 acceptance (spec §60; tests §23.8.2, §23.9): one Start creates exactly one run (double taps do not duplicate);
 * only legal state-machine transitions apply, durably; a phase with failed/missing acceptance evidence never advances;
 * COMPLETED only when every non-waived requirement is VERIFIED; boundary policies hold; recovery never replays a
 * mutating command blindly.
 */
class RunSupervisorTest {

    private val dirs = mutableListOf<File>()
    private fun tempDir(): File = Files.createTempDirectory("eng-p7-").toFile().also { dirs += it }
    @org.junit.After fun cleanup() { dirs.forEach { it.deleteRecursively() }; dirs.clear() }

    private fun controllerWithRun(): Pair<EngineeringRunController, EngineeringStore> {
        val store = EngineeringStore.open(File(tempDir(), "store"))
        val controller = EngineeringRunController(store)
        controller.start("p-7").getOrThrow()
        return controller to store
    }

    private fun withPhases(store: EngineeringStore, vararg phases: EngineeringPhase) {
        store.updateRun(store.listRuns().single().runId) { it.copy(phases = phases.toList()) }
    }

    private fun reportJson(status: String = "completed", phaseId: String = "P03", tests: String = """[{"name":"unit","status":"passed","evidenceRef":"t.log"}]""",
                           modelVerified: Boolean = true, checkpoint: String? = "\"cp-1\"") =
        """{"schemaVersion":1,"runId":"r","phaseId":"$phaseId","status":"$status",
           "worker":{"agent":"opencode","sessionId":"s1","modelCanonicalId":"m","modelIdentityVerified":$modelVerified},
           "requirementsImplemented":[],"requirementsVerified":[],"requirementsBlocked":[],
           "changedFiles":[],"commands":[{"commandRef":"c","exitCode":0}],"tests":$tests,
           "checkpointId":$checkpoint,"nextActionProposal":"next"}"""

    // 1. one trigger: a second Start returns the same live run (§55.2 duplicate suppression)
    @Test fun secondStartReturnsTheSameRun() {
        val (controller, store) = controllerWithRun()
        val first = controller.start("p-7").getOrThrow()
        val second = controller.start("p-7").getOrThrow()
        assertEquals(first.runId, second.runId)
        assertEquals(1, store.listRuns().size)
        // a settled project may start a fresh run
        store.updateRun(first.runId) { it.copy(run = it.run.copy(status = RunStatus.CANCELLED)) }
        assertTrue(store.listRuns().none { it.status !in EngineeringStateMachine.TERMINAL })
        val fresh = controller.start("p-7").getOrThrow()
        assertFalse(fresh.runId == first.runId)
    }

    // 2. only legal transitions apply (§52.1 table)
    @Test fun illegalTransitionsAreRefusedAndStateStays() {
        val (controller, store) = controllerWithRun()
        val runId = store.listRuns().single().runId
        // DRAFT → COMPLETED skips the spine: refused
        assertTrue(controller.transition(runId, RunStatus.COMPLETED).isFailure)
        assertEquals(RunStatus.DRAFT, store.loadRun(runId)!!.run.status)
        // the spine walks legally
        listOf(RunStatus.PREFLIGHT, RunStatus.BINDING, RunStatus.SPEC_DIGEST).forEach {
            assertEquals(it, controller.transition(runId, it).getOrThrow().status)
        }
        // a pause is always available from a live state, and resume re-enters the spine directly (§52.1 set)
        assertEquals(RunStatus.PAUSED_SOURCE_INCOMPLETE, controller.transition(runId, RunStatus.PAUSED_SOURCE_INCOMPLETE).getOrThrow().status)
        assertEquals(RunStatus.SPEC_DIGEST, controller.transition(runId, RunStatus.SPEC_DIGEST).getOrThrow().status)
        // terminal states are terminal
        controller.transition(runId, RunStatus.CANCELLED).getOrThrow()
        assertTrue(controller.transition(runId, RunStatus.PREFLIGHT).isFailure)
    }

    // 3. a phase report without real acceptance evidence never advances (§9.5.2)
    @Test fun phaseWithoutEvidenceStaysOpen() {
        val (controller, store) = controllerWithRun()
        val runId = store.listRuns().single().runId
        listOf(RunStatus.PREFLIGHT, RunStatus.BINDING, RunStatus.SPEC_DIGEST, RunStatus.REPO_DISCOVERY,
            RunStatus.REQUIREMENT_MAPPING, RunStatus.READY, RunStatus.RUNNING_PHASE).forEach { controller.transition(runId, it).getOrThrow() }
        withPhases(store, EngineeringPhase(phaseId = "P03", order = 3, status = PhaseStatus.RUNNING))
        // a lying report: model says completed but a test failed
        val failing = controller.applyPhaseReport(runId, reportJson(tests = """[{"name":"unit","status":"failed","evidenceRef":"t.log"}]"""))
        assertTrue(failing.getOrThrow() is EngineeringRunController.ApplyOutcome.PhaseStayedOpen)
        assertEquals(PhaseStatus.RUNNING, store.loadRun(runId)!!.phases.single().status)
        // a malformed report never closes anything
        assertTrue(controller.applyPhaseReport(runId, "{oops").getOrThrow() is EngineeringRunController.ApplyOutcome.PhaseStayedOpen)
        // the genuine report closes the phase and moves the run to the decision state
        val done = controller.applyPhaseReport(runId, reportJson())
        assertEquals("P03", (done.getOrThrow() as EngineeringRunController.ApplyOutcome.PhaseCompleted).phaseId)
        assertEquals(PhaseStatus.COMPLETED, store.loadRun(runId)!!.phases.single().status)
        assertEquals(RunStatus.NEXT_PHASE_DECISION, store.loadRun(runId)!!.run.status)
    }

    // 4. COMPLETED only when every non-waived requirement is VERIFIED (§52.1)
    @Test fun completionRequiresAllNonWaivedVerified() {
        val (controller, store) = controllerWithRun()
        val runId = store.listRuns().single().runId
        val ledger = RequirementLedger(store)
        ledger.ingest(runId, listOf(
            RequirementRecord("SPEC-1", "ab12", "§1", "one", evidenceType = EvidenceLevel.COMMAND_EXIT),
            RequirementRecord("SPEC-2", "ab12", "§2", "two", evidenceType = EvidenceLevel.COMMAND_EXIT),
            RequirementRecord("SPEC-3", "ab12", "§3", "three", evidenceType = EvidenceLevel.COMMAND_EXIT)))
        // walk DRAFT→…→RUNNING_PHASE→VERIFY→REVIEW→DECISION legally
        listOf(RunStatus.PREFLIGHT, RunStatus.BINDING, RunStatus.SPEC_DIGEST, RunStatus.REPO_DISCOVERY,
            RunStatus.REQUIREMENT_MAPPING, RunStatus.READY, RunStatus.RUNNING_PHASE, RunStatus.PHASE_VERIFY,
            RunStatus.PHASE_REVIEW, RunStatus.NEXT_PHASE_DECISION).forEach { controller.transition(runId, it).getOrThrow() }
        // nothing verified → refused with the exact blockers
        val refused = controller.tryComplete(runId).getOrThrow()
        assertTrue(refused is EngineeringRunController.CompletionResult.Refused)
        assertTrue((refused as EngineeringRunController.CompletionResult.Refused).why.contains("3 requirement(s)"))
        // verify two, waive one (explicit user decision) → completion opens
        assertTrue(ledger.verify(runId, "SPEC-1", EvidenceLevel.COMMAND_EXIT, "c.log", "h1"))
        assertTrue(ledger.verify(runId, "SPEC-2", EvidenceLevel.COMMAND_EXIT, "c.log", "h2"))
        ledger.waive(runId, "SPEC-3", "user deferred to a later revision")
        assertTrue(controller.tryComplete(runId).getOrThrow() is EngineeringRunController.CompletionResult.Completed)
        assertEquals(RunStatus.COMPLETED, store.loadRun(runId)!!.run.status)
    }

    // 5. boundary policies (§9.5.2)
    @Test fun boundaryPoliciesHold() {
        val (controller, store) = controllerWithRun()
        val runId = store.listRuns().single().runId
        listOf(RunStatus.PREFLIGHT, RunStatus.BINDING, RunStatus.SPEC_DIGEST, RunStatus.REPO_DISCOVERY,
            RunStatus.REQUIREMENT_MAPPING, RunStatus.READY, RunStatus.RUNNING_PHASE).forEach { controller.transition(runId, it).getOrThrow() }
        withPhases(store, EngineeringPhase(phaseId = "P05", order = 5, status = PhaseStatus.RUNNING, boundaryPolicy = SupervisorPolicyEngine.BOUNDARY_PAUSE_FOR_USER))
        // PAUSE_FOR_USER: the evidence is real so the phase completes, but the run parks at the boundary for the user
        val out = controller.applyPhaseReport(runId, reportJson(phaseId = "P05"), boundaryPolicy = SupervisorPolicyEngine.BOUNDARY_PAUSE_FOR_USER)
        assertTrue(out.getOrThrow() is EngineeringRunController.ApplyOutcome.BoundaryPaused)
        val doc = store.loadRun(runId)!!
        assertEquals(PhaseStatus.COMPLETED, doc.phases.single { it.phaseId == "P05" }.status)
        assertEquals(RunStatus.PAUSED_USER_INPUT, doc.run.status)
        assertTrue(doc.run.errorClass!!.contains("paused at the boundary"))
        // the pure boundary rule, pinned:
        assertFalse(SupervisorPolicyEngine.boundaryAllowsAdvance(SupervisorPolicyEngine.BOUNDARY_PAUSE_FOR_USER, gateClosed = true, workerRequestedUserDecision = false))
        assertFalse(SupervisorPolicyEngine.boundaryAllowsAdvance(SupervisorPolicyEngine.BOUNDARY_PAUSE_ON_DECISION, gateClosed = true, workerRequestedUserDecision = true))
        assertTrue(SupervisorPolicyEngine.boundaryAllowsAdvance(SupervisorPolicyEngine.BOUNDARY_AUTO_CONTINUE, gateClosed = true, workerRequestedUserDecision = false))
        assertFalse("evidence still decides in auto-continue mode", SupervisorPolicyEngine.boundaryAllowsAdvance(SupervisorPolicyEngine.BOUNDARY_AUTO_CONTINUE, gateClosed = false, workerRequestedUserDecision = false))
    }

    // 6. adaptive answers: instruction wins, risk pauses, inference is recorded (§9.5.1)
    @Test fun supervisorAnswersAreGrounded() {
        val q = SupervisorPolicyEngine.decide(
            question = "Should I run the unit tests?",
            category = "RUN_TESTS",
            explicitInstructions = emptyList(), planDecisions = emptyList(), repositoryFacts = emptyList())
        assertTrue(q is SupervisorPolicyEngine.QuestionDecision.AutoAnswer)
        assertTrue((q as SupervisorPolicyEngine.QuestionDecision.AutoAnswer).answer.inferred)
        // an explicit instruction outranks inference
        val explicit = SupervisorPolicyEngine.decide(
            question = "Which package manager should I use?",
            category = null,
            explicitInstructions = listOf("package manager: use pnpm always"), planDecisions = emptyList(), repositoryFacts = emptyList())
        assertEquals("explicit user instruction", (explicit as SupervisorPolicyEngine.QuestionDecision.AutoAnswer).answer.basis)
        // high-risk categories always pause (§10.2)
        val risky = SupervisorPolicyEngine.decide("May I push to the remote?", "GIT_PUSH", listOf("git push: sure go ahead"), emptyList(), emptyList())
        assertTrue(risky is SupervisorPolicyEngine.QuestionDecision.AskUser)
        // and ambiguity pauses rather than inventing user intent
        val ambiguous = SupervisorPolicyEngine.decide("Should the API return XML or JSON?", null, emptyList(), emptyList(), emptyList())
        assertTrue(ambiguous is SupervisorPolicyEngine.QuestionDecision.AskUser)
    }

    // 7. recovery never replays a mutating command blindly (§52.2 step 12, §55.2)
    @Test fun recoveryReconcilesInsteadOfReplaying() {
        val run = EngineeringRun(runId = "r-7", projectId = "p-7", status = RunStatus.RUNNING_PHASE)
        // worker confirmed the dispatch, no terminal state: reattach and observe — never re-send
        assertTrue(RunRecoveryCoordinator.reconcile(run, dispatchedWorkUnits = listOf("r-7-P03"), confirmedReceipt = true, nativeSnapshotTerminal = "") is RunRecoveryCoordinator.Reconcile.ReattachAndObserve)
        // dispatch never confirmed: safe to re-send (the ledger shows no committed side effects)
        assertTrue(RunRecoveryCoordinator.reconcile(run, listOf("r-7-P03"), confirmedReceipt = false, nativeSnapshotTerminal = "") is RunRecoveryCoordinator.Reconcile.Redispatch)
        // native snapshot says done: collect the report, never replay
        assertTrue(RunRecoveryCoordinator.reconcile(run, listOf("r-7-P03"), true, nativeSnapshotTerminal = "done") is RunRecoveryCoordinator.Reconcile.ReattachAndObserve)
        // snapshot says failed/stopped: re-drive is safe
        assertTrue(RunRecoveryCoordinator.reconcile(run, listOf("r-7-P03"), true, nativeSnapshotTerminal = "stopped") is RunRecoveryCoordinator.Reconcile.Redispatch)
        // nothing on record: read the snapshot first
        assertTrue(RunRecoveryCoordinator.reconcile(run, emptyList(), false, "") is RunRecoveryCoordinator.Reconcile.NeedsSnapshot)
        // settled runs are left untouched
        assertTrue(RunRecoveryCoordinator.reconcile(run.copy(status = RunStatus.COMPLETED), listOf("x"), true, "") is RunRecoveryCoordinator.Reconcile.AlreadySettled)
    }

    // 8. the phase DAG: dependency-ordered readiness and cycle refusal (§9.3)
    @Test fun phaseGraphOrdersAndRefusesCycles() {
        val a = EngineeringPhase(phaseId = "A", order = 1)
        val b = EngineeringPhase(phaseId = "B", order = 2, dependencies = listOf("A"))
        val c = EngineeringPhase(phaseId = "C", order = 3, dependencies = listOf("B"))
        assertEquals(listOf("A"), PhaseCoordinator.readyPhases(listOf(a, b, c)).map { it.phaseId })
        assertEquals(listOf("B"), PhaseCoordinator.readyPhases(listOf(a.copy(status = PhaseStatus.COMPLETED), b, c)).map { it.phaseId })
        assertTrue(PhaseCoordinator.validateGraph(listOf(a, b, c)).isEmpty())
        val cyclic = listOf(
            EngineeringPhase("X", 1, dependencies = listOf("Y")), EngineeringPhase("Y", 2, dependencies = listOf("X")))
        assertTrue(PhaseCoordinator.validateGraph(cyclic).any { it.contains("cycle") })
        val dangling = listOf(EngineeringPhase("Z", 1, dependencies = listOf("NOPE")))
        assertTrue(PhaseCoordinator.validateGraph(dangling).any { it.contains("unknown phase") })
    }
}

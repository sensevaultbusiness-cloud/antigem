package ai.antigem.data.engineering.runner

import ai.antigem.data.engineering.ledger.RequirementLedger
import ai.antigem.data.engineering.ledger.WorkerReportValidator
import ai.antigem.data.engineering.model.EngineeringRun
import ai.antigem.data.engineering.model.EngineeringRunDocument
import ai.antigem.data.engineering.model.RunStatus
import ai.antigem.data.engineering.store.EngineeringStore

/**
 * The one-trigger run controller (spec §52.2, §60 P07): creates exactly one durable run per Start, walks the
 * [EngineeringStateMachine] table only, persists every transition before any side effect, applies phase reports
 * through the strict P06 gate, and pauses/resumes deterministically. The worker-session seam stays with the
 * WorkerAdapter facade (P04): this controller owns the ledger and the decisions, never a second terminal.
 */
class EngineeringRunController(private val store: EngineeringStore) {

    // ------------------------------------------------------------------ start (one trigger)

    /** Idempotent by §55.2: a second Start while a run is live returns the SAME run, never a duplicate. */
    fun start(projectId: String): Result<EngineeringRun> = runCatching {
        val existing = store.listRuns().firstOrNull { it.projectId == projectId && it.status !in EngineeringStateMachine.TERMINAL }
        if (existing != null) return@runCatching existing // one Run button press ⇒ one active run
        val run = EngineeringRun(
            runId = "r_" + java.util.UUID.randomUUID().toString().replace("-", "").take(12),
            projectId = projectId, status = RunStatus.DRAFT,
            startGeneration = 1, startedAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
        store.saveRun(EngineeringRunDocument(run = run))
        run
    }

    // ------------------------------------------------------------------ transitions (durable, auditable, legal)

    /** Applies a transition only when the state machine allows it; the persisted state is written FIRST. */
    fun transition(runId: String, to: String, errorClass: String? = null): Result<EngineeringRun> = runCatching {
        val doc = store.loadRun(runId) ?: error("no run $runId")
        val from = doc.run.status
        if (from == to) return@runCatching doc.run
        require(EngineeringStateMachine.canTransition(from, to)) {
            "illegal transition ${from}→$to refused by the state machine (§52.1)"
        }
        store.updateRun(runId) { d ->
            d.copy(run = d.run.copy(status = to, updatedAt = System.currentTimeMillis(), errorClass = errorClass ?: d.run.errorClass))
        } ?: error("run vanished during transition")
        store.loadRun(runId)!!.run
    }

    // ------------------------------------------------------------------ phase completion (evidence-gated)

    /**
     * Applies a validated phase report (P06): real acceptance evidence closes the phase; a report with failed
     * tests/blocked requirements/none-run tests leaves the phase open with the reason recorded; and when the evidence
     * passes but the phase's boundary policy says pause, the completed phase is recorded and the run parks on
     * PAUSED_USER_INPUT for the user's boundary review (§9.5.2 PAUSE_FOR_USER / PAUSE_ON_DECISION).
     */
    fun applyPhaseReport(runId: String, reportRaw: String, boundaryPolicy: String = SupervisorPolicyEngine.BOUNDARY_AUTO_CONTINUE): Result<ApplyOutcome> = runCatching {
        val verdict = WorkerReportValidator.parse(reportRaw)
        val report = (verdict as? WorkerReportValidator.Verdict.Valid)?.report
            ?: return@runCatching ApplyOutcome.PhaseStayedOpen((verdict as WorkerReportValidator.Verdict.Invalid).why)
        val runState = store.loadRun(runId)?.run?.status
            ?: return@runCatching ApplyOutcome.PhaseStayedOpen("no run $runId")
        if (runState !in listOf(RunStatus.RUNNING_PHASE, RunStatus.PHASE_VERIFY, RunStatus.PHASE_REVIEW))
            return@runCatching ApplyOutcome.PhaseStayedOpen("phase reports apply during phase execution (§52.1), not while the run is $runState")
        store.updateRun(runId) { doc ->
            doc.copy(phases = doc.phases.map {
                if (it.phaseId == report.phaseId) it.copy(checkpointId = report.checkpointId) else it
            })
        }
        val doc = store.loadRun(runId)!!
        if (doc.phases.none { it.phaseId == report.phaseId })
            return@runCatching ApplyOutcome.PhaseStayedOpen("report names phase ${report.phaseId}, which is not in the run's plan")
        val evidenceClosed = WorkerReportValidator.gateClosesPhase(report)
        if (!evidenceClosed) {
            transition(runId, RunStatus.PHASE_VERIFY, errorClass = "phase ${report.phaseId} did not pass its acceptance gate")
            return@runCatching ApplyOutcome.PhaseStayedOpen("phase ${report.phaseId} stays open: acceptance gate not satisfied (§9.5.2)")
        }
        // evidence is real: the phase's work is done — record it before the boundary decision
        store.updateRun(runId) { d ->
            d.copy(phases = d.phases.map {
                if (it.phaseId == report.phaseId) it.copy(status = ai.antigem.data.engineering.model.PhaseStatus.COMPLETED,
                    endedAt = System.currentTimeMillis(), checkpointId = report.checkpointId) else it
            })
        }
        val advance = SupervisorPolicyEngine.boundaryAllowsAdvance(boundaryPolicy, evidenceClosed, report.requiresUser)
        if (!advance) {
            transition(runId, RunStatus.PAUSED_USER_INPUT, errorClass = "phase ${report.phaseId} completed; paused at the boundary for the user")
            return@runCatching ApplyOutcome.BoundaryPaused(report.phaseId)
        }
        // advance along the spine: verify → review → decision (§52.1)
        if (runState == RunStatus.RUNNING_PHASE) transition(runId, RunStatus.PHASE_VERIFY).getOrThrow()
        if (store.loadRun(runId)!!.run.status == RunStatus.PHASE_VERIFY) transition(runId, RunStatus.PHASE_REVIEW).getOrThrow()
        transition(runId, RunStatus.NEXT_PHASE_DECISION, errorClass = null)
        ApplyOutcome.PhaseCompleted(report.phaseId)
    }

    sealed class ApplyOutcome {
        data class PhaseCompleted(val phaseId: String) : ApplyOutcome()
        /** The phase's evidence passed but the boundary policy parks the run for the user (§9.5.2). */
        data class BoundaryPaused(val phaseId: String) : ApplyOutcome()
        data class PhaseStayedOpen(val why: String) : ApplyOutcome()
    }

    // ------------------------------------------------------------------ completion (all non-waived VERIFIED)

    fun tryComplete(runId: String): Result<CompletionResult> = runCatching {
        val ledger = RequirementLedger(store)
        val summary = ledger.summary(runId) ?: return@runCatching CompletionResult.Refused("no run $runId")
        val notWaived = summary.ids.filter { id -> ledger.record(runId, id)?.status != ai.antigem.data.engineering.model.RequirementStatus.WAIVED_BY_USER }
        val counts = summary.byStatus
        val pending = notWaived.filter { ledger.record(runId, it)?.status != ai.antigem.data.engineering.model.RequirementStatus.VERIFIED }
        val check = EngineeringStateMachine.completionCheck(counts, pending)
        if (!check.canComplete) {
            store.updateRun(runId) { d -> d.copy(run = d.run.copy(errorClass = check.blockers.firstOrNull())) }
            return@runCatching CompletionResult.Refused(check.blockers.joinToString("; "))
        }
        val doc = store.loadRun(runId)!!
        if (doc.run.status != RunStatus.NEXT_PHASE_DECISION)
            return@runCatching CompletionResult.Refused("COMPLETED only follows NEXT_PHASE_DECISION (§52.1 spine), not ${doc.run.status}")
        transition(runId, RunStatus.COMPLETED).getOrThrow()
        CompletionResult.Completed
    }

    sealed class CompletionResult {
        object Completed : CompletionResult()
        data class Refused(val why: String) : CompletionResult()
    }
}

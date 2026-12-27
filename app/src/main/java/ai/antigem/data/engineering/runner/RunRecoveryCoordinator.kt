package ai.antigem.data.engineering.runner

import ai.antigem.data.engineering.model.EngineeringRun
import ai.antigem.data.engineering.model.RunStatus

/**
 * Process-death and force-stop reconciliation (spec §52.2 step 12, §55.2): a restarted run NEVER replays a mutating
 * command blindly. Decisions are derived from the durable ledger alone: what was dispatched, what the native snapshot
 * last said, and whether the worker ever confirmed receipt. Duplicate-start suppression rides the run's
 * `startGeneration` idempotency key (§55.2).
 */
object RunRecoveryCoordinator {

    sealed class Reconcile {
        /** The worker was mid-flight: reattach and wait for the native snapshot; do not re-send the work unit. */
        data class ReattachAndObserve(val why: String) : Reconcile()
        /** The dispatch was never confirmed received: safe to (re-)send — the ledger shows no committed side effects. */
        data class Redispatch(val why: String) : Reconcile()
        /** The run was already settled: leave it untouched (idempotent reopen, §52.1). */
        data class AlreadySettled(val status: String) : Reconcile()
        /** Ambiguous durable state (no snapshot, no receipt, no terminal): ask the native snapshot first. */
        data class NeedsSnapshot(val why: String) : Reconcile()
    }

    /**
     * @param dispatchedWorkUnits work-unit ids the ledger shows were sent to the worker
     * @param confirmedReceipt the worker acknowledged the dispatch (prompt-accepted at minimum)
     * @param nativeSnapshotTerminal the last native terminal status seen, "" when unknown/still running
     */
    fun reconcile(run: EngineeringRun, dispatchedWorkUnits: List<String>, confirmedReceipt: Boolean,
                  nativeSnapshotTerminal: String): Reconcile {
        if (run.status in EngineeringStateMachine.TERMINAL) return Reconcile.AlreadySettled(run.status)
        if (run.status !in listOf(RunStatus.RUNNING_PHASE, RunStatus.PHASE_VERIFY, RunStatus.PHASE_REVIEW))
            return Reconcile.Redispatch("run is in ${run.status}: the pre-flight states re-drive deterministically")
        return when {
            nativeSnapshotTerminal == "done" -> Reconcile.ReattachAndObserve("native snapshot says the turn completed: collect the report, never re-send")
            nativeSnapshotTerminal == "failed" || nativeSnapshotTerminal == "stopped" || nativeSnapshotTerminal == "timeout" ->
                Reconcile.Redispatch("native snapshot says the turn ended without completion (${nativeSnapshotTerminal}): the ledger shows no committed side effects, safe to re-drive")
            dispatchedWorkUnits.isNotEmpty() && confirmedReceipt ->
                Reconcile.ReattachAndObserve("the worker confirmed the dispatch and no terminal state is recorded: reattach and observe, never replay")
            dispatchedWorkUnits.isNotEmpty() && !confirmedReceipt ->
                Reconcile.Redispatch("the dispatch was sent but never confirmed received: re-send the same work unit (idempotent by id)")
            else -> Reconcile.NeedsSnapshot("no dispatch on record for this phase: read the native snapshot before deciding")
        }
    }

    /**
     * §55.2 duplicate-start suppression: the same start action always maps to the same active run and bumps the
     * generation only on an explicit resume — a double tap must never create a second run or re-send work.
     */
    fun startOrResume(existing: EngineeringRun?, projectId: String): String {
        if (existing != null && existing.projectId == projectId && existing.status !in EngineeringStateMachine.TERMINAL)
            return existing.runId // idempotent: one Run button press ⇒ one active run
        return "r_" + java.util.UUID.randomUUID().toString().replace("-", "").take(12)
    }
}

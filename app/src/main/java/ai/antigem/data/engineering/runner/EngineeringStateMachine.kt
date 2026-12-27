package ai.antigem.data.engineering.runner

import ai.antigem.data.engineering.model.RequirementStatus
import ai.antigem.data.engineering.model.RunStatus

/**
 * The deterministic run lifecycle (spec §52.1): explicit states, an auditable transition table, and a COMPLETED gate
 * that only opens when every non-waived requirement is VERIFIED. Pure: the controller applies it; transitions that are
 * not in the table are refused (never improvised), and every pause state is resumable without losing the phase.
 */
object EngineeringStateMachine {

    /** The ordered happy-path spine. */
    val SPINE = listOf(
        RunStatus.DRAFT, RunStatus.PREFLIGHT, RunStatus.BINDING, RunStatus.SPEC_DIGEST, RunStatus.REPO_DISCOVERY,
        RunStatus.REQUIREMENT_MAPPING, RunStatus.READY, RunStatus.RUNNING_PHASE, RunStatus.PHASE_VERIFY,
        RunStatus.PHASE_REVIEW, RunStatus.NEXT_PHASE_DECISION, RunStatus.COMPLETED)

    /** Pause states: any of these may resume back into the state that preceded it (§52.1: pauses must survive death). */
    val PAUSED = setOf(
        RunStatus.PAUSED_USER_INPUT, RunStatus.PAUSED_APPROVAL, RunStatus.PAUSED_MODEL_ROUTE,
        RunStatus.PAUSED_WORKER_UNAVAILABLE, RunStatus.PAUSED_ENVIRONMENT, RunStatus.PAUSED_SOURCE_INCOMPLETE)

    val TERMINAL = setOf(RunStatus.COMPLETED, RunStatus.FAILED_TERMINAL, RunStatus.CANCELLED)

    /** Legal forward transitions along the spine (index i → i+1). */
    private fun nextOnSpine(state: String): String? {
        val i = SPINE.indexOf(state)
        return if (i in 0 until SPINE.size - 1) SPINE[i + 1] else null
    }

    /** A pause may be entered from any non-terminal state and resumed directly back into a spine state. */
    fun canTransition(from: String, to: String): Boolean = when {
        from == to -> false // a non-transition is not a transition
        to in PAUSED -> from !in TERMINAL && from !in PAUSED // pause target stays bound to the pre-pause state
        from in PAUSED -> to in SPINE && to != RunStatus.COMPLETED // resume: re-enter a live spine state
        to == RunStatus.RUNNING_PHASE && from == RunStatus.NEXT_PHASE_DECISION -> true // the phase loop repeats
        to == RunStatus.FAILED_RECOVERABLE && from !in TERMINAL -> true
        (to == RunStatus.BLOCKED_SECURITY || to == RunStatus.BLOCKED_CONFLICT) && from !in TERMINAL -> true
        to == RunStatus.FAILED_TERMINAL || to == RunStatus.CANCELLED -> from !in TERMINAL
        nextOnSpine(from) == to -> true
        else -> false
    }

    /** §52.1: COMPLETED only when every non-waived requirement is VERIFIED. */
    data class CompletionCheck(val canComplete: Boolean, val blockers: List<String>)

    fun completionCheck(counts: Map<String, Int>, pendingIds: List<String>): CompletionCheck {
        val notVerified = counts[RequirementStatus.UNMAPPED] ?: 0
        val mapped = counts[RequirementStatus.MAPPED] ?: 0
        val inProgress = counts[RequirementStatus.IN_PROGRESS] ?: 0
        val implemented = counts[RequirementStatus.IMPLEMENTED] ?: 0
        val blocked = counts[RequirementStatus.BLOCKED] ?: 0
        val outstanding = notVerified + mapped + inProgress + implemented + blocked
        return if (outstanding == 0) CompletionCheck(true, emptyList())
        else CompletionCheck(false, listOf("$outstanding requirement(s) not VERIFIED: ${pendingIds.take(8).joinToString(", ")}"))
    }
}

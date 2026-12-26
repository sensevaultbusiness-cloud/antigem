package ai.antigem.data.teams.tasks

import ai.antigem.data.teams.TaskStatus
import ai.antigem.data.teams.TeamTask

/** Maximum review-rework rounds before the task parks on [TaskStatus.NEEDS_YOU] for the user (spec §53). */
const val MAX_REWORK = 2

/**
 * The typed review gate (docs/teams/04-tasks.md § review; spec §53): a reviewer can settle a task only through a
 * *successful* turn whose answer is exactly `PASS` — and only when the task's own acceptance evidence is not blank.
 * Reviewer failure, timeout, interruption, blank output, a prefixed answer such as `PASS (could not check)` and
 * unknown/decorated text are never a pass: they park the task on [TaskStatus.NEEDS_YOU] for the user, and they never
 * count as a review signal for growth. Unresolved issues after [MAX_REWORK] rounds park it too: only the
 * user may accept the remaining issues, through [TaskEngine.acceptWithKnownIssues] — which is recorded as its own
 * acceptance, never as a reviewer pass.
 *
 * Pure by design (no TeamCore/db): every branch is unit-testable, and TaskEngine only applies the decision.
 */
sealed class ReviewOutcome {
    /** The reviewer turn finished and answered exactly `PASS`. */
    data class Pass(val raw: String) : ReviewOutcome()
    /** The reviewer turn finished and listed issues. */
    data class Issues(val text: String) : ReviewOutcome()
    /** The reviewer turn did not finish: failed, timed out or was stopped. */
    data class Unavailable(val turnStatus: String, val error: String?) : ReviewOutcome()
    /** The reviewer turn finished but the answer is not a valid verdict (blank, prefixed, decorated or unknown). */
    data class Invalid(val text: String, val why: String) : ReviewOutcome()
}

/**
 * Normalizes a reviewer turn into a [ReviewOutcome]. [turnStatus] is TurnRunner's `done|failed|timeout|stopped`.
 */
fun parseReviewVerdict(turnStatus: String, turnText: String, turnError: String?): ReviewOutcome {
    if (turnStatus != "done") return ReviewOutcome.Unavailable(turnStatus, turnError)
    val text = turnText.removePrefix("[reviewer]").trim()
    if (text.isBlank()) return ReviewOutcome.Invalid(text, "empty response")
    val body = text.trim().trimStart('*', '#', '>', ' ').trim()
    val token = body.trimEnd('.', '!', ' ').uppercase()
    return when {
        token == "PASS" -> ReviewOutcome.Pass(text)
        token.startsWith("ISSUES") -> ReviewOutcome.Issues(body.removePrefix("ISSUES").removePrefix(":").trim().ifBlank { text })
        else -> ReviewOutcome.Invalid(text, "not an exact PASS or ISSUES answer")
    }
}

/** What TaskEngine must do with a task after a reviewer turn. Pure: TaskEngine applies, never re-decides. */
data class ReviewGateDecision(
    /** The next [TaskStatus] to persist. */
    val status: String,
    /** A short stable reason for the activity record ("pass", "issues", "rework-exhausted", …). */
    val reason: String,
    /** The card question for a user decision, or null to leave the task's question as it is. */
    val question: String? = null,
    /** How much to add to the task's rework counter (0 or 1). */
    val reworkDelta: Int = 0,
    /** True only for a genuine reviewer pass: set doneAt and settle (dependents may then start). */
    val settleAsDone: Boolean = false,
    /** true/false = record this growth signal; null = reviewer produced no valid outcome, record nothing. */
    val growthSignal: Boolean? = null,
    /** Non-null = send the owner back to work with this text (and kick the scheduler). */
    val ownerLetter: String? = null
)

/**
 * Decides a task's next state from a reviewer outcome ([MAX_REWORK] rounds maximum). The one rule:
 * **no path here settles a task without a genuine, evidenced pass** — reviewer failure, invalid answers and exhausted
 * rework all park on [TaskStatus.NEEDS_YOU] (which is not in [TaskStatus.SETTLED], so dependents stay blocked).
 *
 * [criteriaVerified] is the app's own evidence check: a task that declared `doneWhen` must have non-blank `evidence`
 * (commands or file changes the app saw) before a reviewer PASS may settle it — spec §53.2 "insufficient evidence
 * is not PASS". Tasks without a `doneWhen` have no machine-checkable acceptance criterion, so the reviewer decides.
 */
fun decideReview(t: TeamTask, outcome: ReviewOutcome, criteriaVerified: Boolean = criteriaVerified(t)): ReviewGateDecision = when (outcome) { // uses [MAX_REWORK]
    is ReviewOutcome.Pass ->
        if (criteriaVerified) ReviewGateDecision(
            status = TaskStatus.DONE, reason = "pass", settleAsDone = true, growthSignal = true
        )
        else ReviewGateDecision(
            status = TaskStatus.NEEDS_YOU, reason = "insufficient-evidence",
            question = "The reviewer answered PASS, but the app saw no commands or file changes for this task's 'done when'. " +
                "Accept it with known issues, send it back to the owner, or add evidence first.",
            growthSignal = true
        )
    is ReviewOutcome.Issues ->
        if (t.rework >= MAX_REWORK) ReviewGateDecision(
            status = TaskStatus.NEEDS_YOU, reason = "rework-exhausted",
            question = "The reviewer found issues $MAX_REWORK times (rework budget used):\n${outcome.text.take(1_500)}\n" +
                "Decide: accept with known issues, send it back to the owner, reassign the reviewer, or cancel.",
            growthSignal = false
        )
        else ReviewGateDecision(
            status = TaskStatus.DOING, reason = "issues", reworkDelta = 1, growthSignal = false,
            ownerLetter = "${outcome.text.take(2_000)}"
        )
    is ReviewOutcome.Unavailable -> ReviewGateDecision(
        status = TaskStatus.NEEDS_YOU, reason = "review-unavailable",
        question = "The reviewer could not check this task (turn ${outcome.turnStatus}" +
            (outcome.error?.let { ": ${it.take(300)}" } ?: "") + "). It is NOT accepted. " +
            "Decide: retry the review, send it back to the owner, accept with known issues, or cancel.",
        growthSignal = null
    )
    is ReviewOutcome.Invalid -> ReviewGateDecision(
        status = TaskStatus.NEEDS_YOU, reason = "review-invalid",
        question = "The reviewer's answer was not a valid verdict (${outcome.why}). It is NOT accepted. " +
            "Decide: retry the review, send it back to the owner, accept with known issues, or cancel.",
        growthSignal = null
    )
}

/** The app's machine-checkable acceptance evidence: non-blank `evidence`, or no `doneWhen` declared to check. */
fun criteriaVerified(t: TeamTask): Boolean = t.doneWhen.isNullOrBlank() || t.evidence.isNotBlank()

/** The note recorded when the user accepts a task with known issues — deliberately distinct from a reviewer pass. */
const val ACCEPTED_WITH_ISSUES_NOTE = "user accepted with known issues (not a reviewer pass)"

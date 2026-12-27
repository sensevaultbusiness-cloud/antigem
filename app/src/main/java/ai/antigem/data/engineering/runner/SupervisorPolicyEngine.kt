package ai.antigem.data.engineering.runner

/**
 * The Supervisor Policy Engine (spec §9.5, §9.5.1, §9.5.2, §52.3): decides, deterministically and evidence-bound,
 * whether a worker question is auto-answered, answered by safe inference, or must pause for the user — and how a phase
 * boundary is crossed. It never fabricates user intent and never promotes an inference into permanent policy.
 */
object SupervisorPolicyEngine {

    /** §10/§59: categories that always require an explicit human decision — never auto-approved. */
    val ALWAYS_USER = setOf(
        "GIT_PUSH", "PRODUCTION_DEPLOY", "DATABASE_WRITE", "CLOUD_SPEND", "CLOUD_UPLOAD",
        "CREDENTIAL_CHANGE", "SIGNING", "EXTERNAL_ACCOUNT", "DELETE_DATA", "LAN_EXPOSE",
        "SCOPE_CHANGE", "MODEL_SUBSTITUTION", "PUBLISHING")

    /** What grounded an answer (§9.5.1's ladder — recorded, never silently upgraded). */
    data class Answer(val text: String, val basis: String, val inferred: Boolean = false)

    sealed class QuestionDecision {
        data class AutoAnswer(val answer: Answer) : QuestionDecision()
        /** No saved instruction, plan or safe inference covers it: pause and ask (§52.3 pause list). */
        data class AskUser(val why: String) : QuestionDecision()
    }

    /**
     * Answers a routine worker question from the ladder (§9.5.1): explicit user instruction → accepted plan decision
     * → verified repository fact → safe reversible inference → ask the user. High-risk categories always ask.
     */
    fun decide(
        question: String,
        category: String?,
        explicitInstructions: List<String>,
        planDecisions: List<String>,
        repositoryFacts: List<String>
    ): QuestionDecision {
        if (category in ALWAYS_USER) return QuestionDecision.AskUser("'$category' is on the always-ask list (§10.2)")
        explicitInstructions.firstOrNull { it.isNotBlank() && question.contains(it.substringBefore(':'), ignoreCase = true) }
            ?.let { return QuestionDecision.AutoAnswer(Answer(it, "explicit user instruction")) }
        planDecisions.firstOrNull { it.isNotBlank() && question.contains(it.substringBefore(':'), ignoreCase = true) }
            ?.let { return QuestionDecision.AutoAnswer(Answer(it, "accepted plan decision")) }
        repositoryFacts.firstOrNull { it.isNotBlank() && question.contains(it.substringBefore(':'), ignoreCase = true) }
            ?.let { return QuestionDecision.AutoAnswer(Answer(it, "verified repository fact")) }
        // safe inference: reversible, low-risk convention choices inside the workspace (§9.5.1 rung 4)
        return when {
            category == null && looksRoutineContinuation(question) ->
                QuestionDecision.AutoAnswer(Answer("yes — continue with the accepted plan", "safe_inference", inferred = true))
            category == "RUN_TESTS" || category == "RUN_LINT" || category == "CONTINUE_PHASE" ->
                QuestionDecision.AutoAnswer(Answer("yes", "safe_inference", inferred = true))
            else -> QuestionDecision.AskUser("no saved instruction, plan decision or repository fact covers this question")
        }
    }

    private fun looksRoutineContinuation(q: String): Boolean {
        val routine = listOf("should i start", "continue", "next phase", "may i run the tests", "proceed")
        return routine.any { q.contains(it, ignoreCase = true) }
    }

    // ------------------------------------------------------------------ phase boundaries (§9.5.2)

    const val BOUNDARY_AUTO_CONTINUE = "AUTO_CONTINUE_ON_ACCEPTANCE"
    const val BOUNDARY_PAUSE_FOR_USER = "PAUSE_FOR_USER"
    const val BOUNDARY_PAUSE_ON_DECISION = "PAUSE_ON_DECISION"

    /**
     * §9.5.2: advance only when the phase policy allows it AND the acceptance evidence is real. A completed-looking
     * phase with failed/missing evidence never advances; a PAUSE_FOR_USER boundary never advances on its own.
     */
    fun boundaryAllowsAdvance(boundaryPolicy: String, gateClosed: Boolean, workerRequestedUserDecision: Boolean): Boolean = when (boundaryPolicy) {
        BOUNDARY_PAUSE_FOR_USER -> false
        BOUNDARY_PAUSE_ON_DECISION -> gateClosed && !workerRequestedUserDecision
        else -> gateClosed // AUTO_CONTINUE_ON_ACCEPTANCE: evidence still decides (§9.5.2's core rule)
    }
}

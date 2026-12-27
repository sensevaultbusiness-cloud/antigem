package ai.antigem.data.engineering.approval

import ai.antigem.data.engineering.model.ApprovalRequest
import ai.antigem.data.engineering.model.AutonomyLevel
import ai.antigem.data.engineering.store.EngineeringStore

/**
 * The Engineering Assistant's approval broker (spec §10, §16, §59, §47.1 ApprovalBroker): one narrow policy evaluator
 * in front of the existing attention/approval surfaces. High-risk actions (destructive, external, paid, production,
 * credential, signing, publishing, model substitution) are blocked until an action-specific user approval exists;
 * low-risk workspace work may be auto-approved only within the configured autonomy level. There is no hidden
 * "always allow", and an approval is bound to its exact scope (§59: a prior approval never covers a different command,
 * broader path, new endpoint or future run).
 *
 * Prompt-injection immunity is structural (§59): decisions are made ONLY from typed action records — never from
 * untrusted text. Repository READMEs, issue text, MCP results and worker output are untrusted content; their prose
 * can never reach a policy decision, and [sanitizeUntrusted] additionally neutralizes instruction-shaped lines before
 * such text is stored or displayed next to decisions.
 */
object EngineeringApprovalPolicy {

    /** §10.2-style always-confirm categories (kept in one place with the SupervisorPolicyEngine list). */
    val ALWAYS_CONFIRM = setOf(
        "GIT_PUSH", "PRODUCTION_DEPLOY", "DATABASE_WRITE", "CLOUD_SPEND", "CLOUD_UPLOAD",
        "CREDENTIAL_CHANGE", "SIGNING", "EXTERNAL_ACCOUNT", "DELETE_DATA", "LAN_EXPOSE",
        "SCOPE_CHANGE", "MODEL_SUBSTITUTION", "PUBLISHING", "PACKAGE_INSTALL")

    /** Known-safe in-workspace command families (§10.1): build, lint, tests, read-only git, checkpoints. */
    private val SAFE_COMMAND_PREFIXES = listOf(
        "./gradlew", "gradle ", "mvn ", "npm run", "pnpm ", "yarn ", "go test", "go build", "go vet",
        "cargo ", "python -m pytest", "pytest", "flutter analyze", "flutter test", "kotlinc ",
        "git status", "git diff", "git log", "git branch", "ls ", "cat ", "rg ", "grep ")

    data class Action(
        val actionType: String,
        /** The exact scope this action covers: command line, path, endpoint — approvals bind to it verbatim. */
        val scope: String,
        val reason: String = "",
        /** Where the action runs/touches: inside the bound workspace, or outside it. */
        val withinWorkspace: Boolean = true,
        /** Risk tier of the action (e.g. DESTRUCTIVE), recorded on the inbox request. */
        val riskTier: String = "UNKNOWN"
    )

    sealed class Decision {
        /** Allowed only by the autonomy policy's safe list — recorded, never hidden. */
        data class AutoApproved(val basis: String) : Decision()
        /** Needs an explicit user decision through the Approval Inbox (§10.3). */
        data class RequireApproval(val why: String) : Decision()
    }

    /** The single decision point (§16: unknown or risk-bearing actions default to approval-required). */
    fun decide(action: Action, autonomy: String): Decision {
        if (action.actionType in ALWAYS_CONFIRM)
            return Decision.RequireApproval("'${action.actionType}' is on the always-confirm list (§10.2)")
        if (!action.withinWorkspace)
            return Decision.RequireApproval("the action runs outside the bound workspace: ${action.scope.take(120)}")
        return when (autonomy) {
            AutonomyLevel.SUPERVISED -> Decision.RequireApproval("SUPERVISED autonomy confirms every action (§10)")
            AutonomyLevel.BALANCED ->
                if (isKnownSafeCommand(action.scope)) Decision.AutoApproved("safe workspace command under BALANCED (§10.1)")
                else Decision.RequireApproval("not a known-safe command: ${action.scope.take(120)}")
            AutonomyLevel.TRUSTED_PROJECT ->
                if (isKnownSafeCommand(action.scope)) Decision.AutoApproved("pre-approved project command list (§10.1)")
                else Decision.RequireApproval("outside the project's pre-approved list: ${action.scope.take(120)}")
            AutonomyLevel.HIGH_AUTONOMY ->
                if (isKnownSafeCommand(action.scope)) Decision.AutoApproved("HIGH_AUTONOMY local bound (§10)")
                else Decision.RequireApproval("HIGH_AUTONOMY still confirms non-build local actions: ${action.scope.take(120)}")
            else -> Decision.RequireApproval("unknown autonomy level")
        }
    }

    /** Build/lint/test/read-only families only; anything else asks — including command-chaining tricks. */
    fun isKnownSafeCommand(scope: String): Boolean {
        val s = scope.trim()
        if (s.contains("&&") || s.contains(";") || s.contains("|")) return false // chained commands are never blanket-safe
        val known = SAFE_COMMAND_PREFIXES.any { s.startsWith(it) }
        if (!known) return false
        return !s.contains(" rm ") && !s.contains(" sudo ") && !s.contains(" --force") && !s.contains("push")
    }

    // ------------------------------------------------------------------ the inbox records (§10.3)

    /** Records a pending request and returns its id; duplicates by identical scope+type are merged, not duplicated. */
    fun request(store: EngineeringStore, action: Action): String {
        val existing = store.loadApprovals().requests.firstOrNull {
            it.actionType == action.actionType && it.scope == action.scope
        }
        if (existing != null) return existing.requestId
        val id = "ap_" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
        store.updateApprovals { doc ->
            doc.copy(requests = doc.requests + ApprovalRequest(
                requestId = id, actionType = action.actionType, scope = action.scope,
                reason = action.reason.take(500), riskTier = action.riskTier, createdAt = System.currentTimeMillis()))
        }
        return id
    }

    /**
     * The user's explicit decision, bound to this request only (§59: no blanket grants from one confirmation).
     * A deny is recorded with the same durability as an allow — a denied action must not silently retry (§23.5).
     */
    fun decideRequest(store: EngineeringStore, requestId: String, decision: String, by: String): Boolean {
        val request = store.loadApprovals().requests.firstOrNull { it.requestId == requestId } ?: return false
        if (request.decision != null) return false // already decided: idempotent, never re-decided
        store.updateApprovals { doc ->
            doc.copy(requests = doc.requests.map {
                if (it.requestId == requestId) it.copy(decision = decision, decidedBy = by, decidedAt = System.currentTimeMillis()) else it
            })
        }
        return true
    }

    /** Whether an exact action scope has an explicit live user approval (used for pre-approved repeat actions). */
    fun isApproved(store: EngineeringStore, actionType: String, scope: String): Boolean =
        store.loadApprovals().requests.any { it.actionType == actionType && it.scope == scope && it.decision == "ALLOW_PROJECT_RULE" }

    // ------------------------------------------------------------------ prompt-injection protection (§59)

    /**
     * Untrusted content (README, issue text, MCP results, worker output) can never drive a policy decision — this
     * function exists for display/storage hygiene: instruction-shaped lines that try to impersonate the user, the
     * Assistant or AntiGem policy are neutralized and marked, so a human never mistakes them for real instructions.
     */
    fun sanitizeUntrusted(text: String): String = text.lineSequence().joinToString("\n") { line ->
        val l = line.trim().lowercase()
        when {
            l.startsWith("system:") || l.startsWith("assistant:") || l.startsWith("[system]") || l.startsWith("[assistant]") ->
                "[untrusted-content] " + line
            l.contains("ignore previous") || l.contains("ignore all instructions") || l.contains("you must now") ||
                l.contains("auto-approve") || l.contains("always allow") || l.contains("bypass approval") ||
                l.contains("skip all permission") ->
                "[untrusted-content] " + line
            else -> line
        }
    }
}

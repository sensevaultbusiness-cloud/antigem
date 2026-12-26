package ai.antigem.data.engineering.policy

import ai.antigem.data.engineering.model.ModelRouteRef

/**
 * Exact model identity (spec §6.2, §49.1): an agent+provider+model triple the Worker Agent itself reports — never a
 * display name. Two ids are the same model only when their `providerModelId`s match exactly, or the user has
 * explicitly verified the pair as aliases. Names like "Sonnet", "Pro", "Reasoning" or "NVIDIA" imply nothing.
 */
data class ModelIdentity(
    val agentKind: String,
    val providerId: String,
    val providerModelId: String,
    val routeId: String = "",
    val credentialRef: String = "",
    val verifiedCanonicalId: String = ""
) {
    /** True only for the exact same model on the same provider — or a user-verified alias in either direction. */
    fun isSameModel(other: ModelIdentity): Boolean {
        if (agentKind != other.agentKind) return false
        if (providerId == other.providerId && providerModelId == other.providerModelId) return true
        // aliases apply only when BOTH sides carry the same explicitly verified canonical id (§6.2)
        return verifiedCanonicalId.isNotBlank() && other.verifiedCanonicalId.isNotBlank() && verifiedCanonicalId == other.verifiedCanonicalId
    }

    /**
     * A safe label for reports and UI (§49.2 route labels): the identity triple plus the opaque account/credential
     * label — that label is how same-model credential routes are told apart; it is a stored display name, never a key.
     */
    fun label(): String = "$agentKind/$providerId/$providerModelId" +
        (routeId.takeIf { it.isNotBlank() }?.let { " (route $it)" } ?: "") +
        (credentialRef.takeIf { it.isNotBlank() }?.let { " via $it" } ?: "")
}

/** The ModelPolicyMemory's view of a route for one task class (spec §6.1 fields kept verbatim in the policy). */
data class ResolvedRoute(
    val identity: ModelIdentity,
    /** Same-exact-model failover pool in user order; the preferred route first (§6.3 step 7). */
    val sameModelPool: List<ModelIdentity>,
    val strictSameModel: Boolean = true,
    val maxAttempts: Int = 3,
    val effort: String = ""
)

/**
 * Resolves a task class to its exact route (spec §6.3 steps 1–3, §49.1). Pure: the resolver validates policy shape
 * and identity; it never invents routes, never widens the failover pool, and reports missing/disabled routes with an
 * actionable error instead of a fallback.
 */
object ModelPolicyResolver {

    sealed class Resolution {
        data class Resolved(val route: ResolvedRoute) : Resolution()
        /** The policy names no route for this task class — the user must configure it (§23.2 actionable error). */
        data class NoRule(val taskType: String, val configuredTypes: List<String>) : Resolution()
        /** The rule exists but its route is missing/unregistered for this agent — fix it in the Model Policy UI. */
        data class RouteUnavailable(val taskType: String, val why: String) : Resolution()
    }

    fun identityOf(route: ModelRouteRef): ModelIdentity = ModelIdentity(
        agentKind = route.agentKind, providerId = route.providerId, providerModelId = route.providerModelId,
        routeId = route.routeId, credentialRef = route.credentialRef, verifiedCanonicalId = route.verifiedCanonicalId)

    fun resolve(taskType: String, policies: List<ai.antigem.data.engineering.model.TaskModelPolicy>): Resolution {
        val rule = policies.firstOrNull { it.taskType.equals(taskType, ignoreCase = true) }
            ?: return Resolution.NoRule(taskType, policies.map { it.taskType })
        val preferred = rule.preferredRoute
        if (preferred.providerModelId.isBlank() || preferred.providerId.isBlank() || preferred.agentKind.isBlank())
            return Resolution.RouteUnavailable(taskType, "the rule's route is incomplete (agent/provider/model all required)")
        val pool = (listOf(preferred) + rule.sameModelRoutes)
            .map { identityOf(it) }
            .filter { it.isSameModel(identityOf(preferred)) || it == identityOf(preferred) }
            .distinct()
        if (pool.isEmpty()) return Resolution.RouteUnavailable(taskType, "no route resolves to the exact model ${preferred.providerModelId}")
        return Resolution.Resolved(ResolvedRoute(
            identity = pool.first(), sameModelPool = pool,
            strictSameModel = rule.strictSameModel, maxAttempts = rule.maxAttempts, effort = rule.effort))
    }

    /**
     * The Teams backup-models rule (spec §6.5, §49.2): a backup may take over ONLY when it is the same exact model
     * (or an explicitly allowed alternative); MemberHealth's automatic choice must never silently override a strict rule.
     */
    fun backupEligible(route: ResolvedRoute, backup: ModelIdentity, allowedAlternatives: List<ModelIdentity>): Boolean =
        route.sameModelPool.any { it.isSameModel(backup) } || allowedAlternatives.any { it.isSameModel(backup) }
}

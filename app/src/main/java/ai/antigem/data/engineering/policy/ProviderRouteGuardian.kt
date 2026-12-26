package ai.antigem.data.engineering.policy

import ai.antigem.data.engineering.model.RouteStatus
import ai.antigem.data.engineering.model.ProviderRouteObservation

/**
 * The Provider Guardian's pure decision core (spec §6.3, §7, §49.2): classifies real failures, walks only the
 * same-exact-model route pool, honors Retry-After, refuses to replay partial streams, and — when every allowed route
 * is exhausted — produces the exact WAITING_FOR_PROVIDER report (§6.3 step 9) so the user knows precisely what to
 * authorize. Quota the upstream does not expose stays UNKNOWN; nothing is guessed, no quota is inferred from a 429.
 */
object ProviderRouteGuardian {

    /** Failure classes from real response signals (§6.3 step 5, §7.4) — hard failures are never transient. */
    object Failure {
        const val RATE_LIMITED = "RATE_LIMITED"
        const val QUOTA_EXHAUSTED = "QUOTA_EXHAUSTED"
        const val AUTH_REQUIRED = "AUTH_REQUIRED"
        const val MODEL_UNAVAILABLE = "MODEL_UNAVAILABLE"
        const val PROVIDER_OUTAGE = "PROVIDER_OUTAGE"
        const val NETWORK_ERROR = "NETWORK_ERROR"
        const val NON_TRANSIENT = "NON_TRANSIENT"
    }

    /** What happened on one attempt, as evidence — the only input the guardian trusts (§7.1: no synthetic probes). */
    data class Attempt(
        val route: ModelIdentity,
        val statusCode: Int,
        val retryAfterMs: Long? = null,
        /** The request streamed partial output before failing: never blindly replayed (§6.3 step 6, §7.4). */
        val streamedPartially: Boolean = false,
        val errorMessage: String? = null
    )

    sealed class Decision {
        data class RetryOnRoute(val route: ModelIdentity, val notBeforeMs: Long) : Decision()
        data class SwitchRoute(val from: ModelIdentity, val to: ModelIdentity) : Decision()
        data class WaitAllRoutesExhausted(val report: ExhaustedReport) : Decision()
        /** A hard failure is never retried/switched on its own; it needs user action or a route change (§7.4). */
        data class DoNotRetry(val failureClass: String, val why: String) : Decision()
    }

    data class ExhaustedReport(
        val taskType: String,
        val requiredModel: String,
        /** One line per tried route: label, status, evidence — labels only, never token/key values (§49.2). */
        val routes: List<String>,
        val userAction: String
    )

    fun classify(attempt: Attempt): String = when {
        attempt.statusCode == 429 -> Failure.RATE_LIMITED
        attempt.statusCode == 401 || attempt.statusCode == 403 -> Failure.AUTH_REQUIRED
        attempt.statusCode in 500..599 -> Failure.PROVIDER_OUTAGE
        attempt.statusCode == 404 -> Failure.MODEL_UNAVAILABLE
        attempt.statusCode == 408 -> Failure.NETWORK_ERROR
        attempt.statusCode >= 400 -> Failure.NON_TRANSIENT
        else -> Failure.NETWORK_ERROR
    }

    /**
     * The next move after a failed attempt (§6.3 steps 4–9). Only same-exact-model routes are tried (§49.2 step 4),
     * Retry-After is honored (step 11), partial streams are not replayed (§7.4), and hard failures never rotate.
     */
    fun next(
        taskType: String,
        route: ResolvedRoute,
        attempt: Attempt,
        observations: List<ProviderRouteObservation>,
        nowMs: Long,
        attemptCount: Int
    ): Decision {
        val failure = classify(attempt)
        // hard classes: never treated as transient, never silently rotated (§23.3: hard 401/caps/invalid ≠ rate limit)
        if (failure == Failure.AUTH_REQUIRED || failure == Failure.NON_TRANSIENT)
            return Decision.DoNotRetry(failure, "hard failure on ${attempt.route.label()}: the user must fix credentials or the request")
        if (attempt.streamedPartially)
            return Decision.DoNotRetry(failure, "the request already streamed partial output; a blind replay could duplicate committed work")
        if (attemptCount >= route.maxAttempts)
            return Decision.DoNotRetry(failure, "attempt budget (${route.maxAttempts}) used on ${attempt.route.label()}")

        val cooldown = cooldownMs(failure, attempt.retryAfterMs)
        val notBefore = nowMs + cooldown

        // walk the same-model pool in user order, skipping the failed route and anything not usable yet
        val failed = attempt.route
        val nextRoute = route.sameModelPool.firstOrNull { candidate ->
            candidate != failed && candidate.isSameModel(route.identity) &&
                observations.none { obs ->
                    obs.providerModelId == candidate.providerModelId && obs.routeId == candidate.routeId &&
                    (obs.status != RouteStatus.HEALTHY && (obs.retryAfter ?: 0) > nowMs)
                }
        }
        return when {
            nextRoute != null -> Decision.SwitchRoute(failed, nextRoute)
            else -> Decision.WaitAllRoutesExhausted(exhaustedReport(taskType, route, observations, nowMs))
        }
    }

    private fun cooldownMs(failure: String, retryAfterMs: Long?): Long = when {
        // documented timing wins; otherwise bounded exponential backoff with jitter is the caller's job (§7.4)
        retryAfterMs != null && retryAfterMs > 0 -> retryAfterMs
        failure == Failure.RATE_LIMITED -> 60_000
        failure == Failure.PROVIDER_OUTAGE -> 120_000
        else -> 30_000
    }

    /** §6.3 step 9 / §23.3: the exact blocked-route report — identity, per-route status with evidence, user action. */
    fun exhaustedReport(taskType: String, route: ResolvedRoute, observations: List<ProviderRouteObservation>, nowMs: Long): ExhaustedReport {
        val lines = route.sameModelPool.map { candidate ->
            val obs = observations.firstOrNull { it.providerModelId == candidate.providerModelId && it.routeId == candidate.routeId }
            val status = obs?.status ?: RouteStatus.UNKNOWN
            val reset = obs?.retryAfter?.let { if (it > nowMs) "· reset at ${it}" else "" } ?: "· reset time unknown"
            "${candidate.label()} · $status · evidence: ${obs?.telemetrySource ?: "none observed"} $reset"
        }
        return ExhaustedReport(
            taskType = taskType,
            requiredModel = route.identity.label(),
            routes = lines,
            userAction = "every approved route for ${route.identity.label()} is unavailable. " +
                "Add or re-authorize another credential route for the SAME model in the worker's own provider settings, " +
                "or approve a different model explicitly in the Model Policy.")
    }
}

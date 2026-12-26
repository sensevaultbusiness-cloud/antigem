package ai.antigem.data.engineering

import ai.antigem.data.engineering.model.ModelRouteRef
import ai.antigem.data.engineering.model.ProviderRouteObservation
import ai.antigem.data.engineering.model.RouteStatus
import ai.antigem.data.engineering.model.TaskModelPolicy
import ai.antigem.data.engineering.policy.ModelIdentity
import ai.antigem.data.engineering.policy.ModelPolicyResolver
import ai.antigem.data.engineering.policy.ProviderRouteGuardian
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P05 acceptance (spec §60; tests §23.2/§23.3): the exact task class selects the exact route; similar names never
 * resolve equal; aliases work only inside the explicit map; strict policy refuses unlisted models; Teams backups
 * cannot override; failover walks same-exact-model routes only; Retry-After honored; partial streams never replayed;
 * hard 401/caps are not transient; exhaustion produces the exact WAITING_FOR_PROVIDER report — no secrets anywhere.
 */
class ProviderRouteGuardianTest {

    private fun policy(
        taskType: String = "BUG_FIX",
        provider: String = "nvidia",
        model: String = "nvidia/llama-3.3-70b",
        sameModelRoutes: List<ModelRouteRef> = emptyList(),
        strict: Boolean = true,
        maxAttempts: Int = 3
    ) = TaskModelPolicy(
        policyId = "mp-1", taskType = taskType,
        preferredRoute = ModelRouteRef(agentKind = "OPENCODE", providerId = provider, providerModelId = model, credentialRef = "account-a", routeId = "route-a"),
        sameModelRoutes = sameModelRoutes, strictSameModel = strict, maxAttempts = maxAttempts)

    private fun routeA() = ModelRouteRef(agentKind = "OPENCODE", providerId = "nvidia", providerModelId = "nvidia/llama-3.3-70b", credentialRef = "account-a", routeId = "route-a")
    private fun routeB() = ModelRouteRef(agentKind = "OPENCODE", providerId = "nvidia", providerModelId = "nvidia/llama-3.3-70b", credentialRef = "account-b", routeId = "route-b")

    // ---- §23.2 model policy

    @Test fun exactTaskClassSelectsExactRoute() {
        val p = policy(taskType = "SECURITY_AUDIT", model = "provider/model-x")
        val r = ModelPolicyResolver.resolve("security_audit", listOf(p))
        assertTrue(r is ModelPolicyResolver.Resolution.Resolved)
        assertEquals("provider/model-x", (r as ModelPolicyResolver.Resolution.Resolved).route.identity.providerModelId)
    }

    @Test fun missingRuleIsActionableNotFallback() {
        val r = ModelPolicyResolver.resolve("WEB_FRONTEND", listOf(policy()))
        assertTrue(r is ModelPolicyResolver.Resolution.NoRule)
        assertEquals("BUG_FIX", (r as ModelPolicyResolver.Resolution.NoRule).configuredTypes.single())
    }

    @Test fun similarNamesNeverResolveEqual() {
        val a = ModelIdentity("OPENCODE", "nvidia", "nvidia/llama-3.3-70b")
        val b = ModelIdentity("OPENCODE", "nvidia", "nvidia/llama-3.3-70b-instruct") // same family, different id
        val c = ModelIdentity("CLAUDE", "claude", "llama-3.3-70b") // same model id, different provider+agent
        assertFalse(a.isSameModel(b))
        assertFalse(a.isSameModel(c))
        assertTrue(a.isSameModel(a.copy(credentialRef = "other-account"))) // same model via another credential ✓
    }

    @Test fun verifiedAliasWorksOnlyInsideTheExplicitMap() {
        val a = ModelIdentity("OPENCODE", "nvidia", "nvidia/llama-3.3-70b", verifiedCanonicalId = "user-verified-llama-70b")
        val b = ModelIdentity("OPENCODE", "other-provider", "their-llama-70b", verifiedCanonicalId = "user-verified-llama-70b")
        val unrelated = ModelIdentity("OPENCODE", "third", "their-llama-70b") // no canonical: name match means nothing
        assertTrue(a.isSameModel(b)) // the user's explicit alias mapping
        assertFalse(a.isSameModel(unrelated))
    }

    @Test fun teamsBackupCannotOverrideStrictPolicy() {
        val resolved = (ModelPolicyResolver.resolve("BUG_FIX", listOf(policy())) as ModelPolicyResolver.Resolution.Resolved).route
        val backupSameModel = ModelIdentity("OPENCODE", "nvidia", "nvidia/llama-3.3-70b", routeId = "member-backup")
        val backupDifferent = ModelIdentity("OPENCODE", "nvidia", "nvidia/nemion-12b", routeId = "member-backup")
        assertTrue(ModelPolicyResolver.backupEligible(resolved, backupSameModel, emptyList()))
        assertFalse("a backup model is never silently substituted under a strict rule", ModelPolicyResolver.backupEligible(resolved, backupDifferent, emptyList()))
        // …unless the user explicitly allowed that alternative
        assertTrue(ModelPolicyResolver.backupEligible(resolved, backupDifferent, listOf(backupDifferent)))
    }

    @Test fun sameModelPoolContainsOnlyExactModelRoutes() {
        val sneaky = ModelRouteRef(agentKind = "OPENCODE", providerId = "nvidia", providerModelId = "nvidia/nemion-12b", credentialRef = "other") // different model!
        val r = ModelPolicyResolver.resolve("BUG_FIX", listOf(policy(sameModelRoutes = listOf(routeB(), sneaky))))
        val pool = (r as ModelPolicyResolver.Resolution.Resolved).route.sameModelPool
        assertEquals(2, pool.size) // preferred + route-b only; the different-model route never enters the pool
        assertTrue(pool.none { it.providerModelId == "nvidia/nemion-12b" })
    }

    // ---- §23.3 same-model credential failover

    @Test fun rateLimitedFailsOverToSameModelRoute() {
        val route = (ModelPolicyResolver.resolve("BUG_FIX", listOf(policy(sameModelRoutes = listOf(routeB())))) as ModelPolicyResolver.Resolution.Resolved).route
        val failed = route.identity
        val d = ProviderRouteGuardian.next("BUG_FIX", route,
            ProviderRouteGuardian.Attempt(failed, statusCode = 429, retryAfterMs = 5_000), emptyList(), nowMs = 100, attemptCount = 1)
        assertTrue(d is ProviderRouteGuardian.Decision.SwitchRoute)
        assertEquals(routeB().credentialRef, (d as ProviderRouteGuardian.Decision.SwitchRoute).to.credentialRef)
    }

    @Test fun authFailureIsHardNeverRotated() {
        val route = (ModelPolicyResolver.resolve("BUG_FIX", listOf(policy(sameModelRoutes = listOf(routeB())))) as ModelPolicyResolver.Resolution.Resolved).route
        val d = ProviderRouteGuardian.next("BUG_FIX", route,
            ProviderRouteGuardian.Attempt(route.identity, statusCode = 401), emptyList(), nowMs = 0, attemptCount = 1)
        assertTrue(d is ProviderRouteGuardian.Decision.DoNotRetry)
        assertEquals(ProviderRouteGuardian.Failure.AUTH_REQUIRED, (d as ProviderRouteGuardian.Decision.DoNotRetry).failureClass)
    }

    @Test fun partialStreamIsNeverReplayed() {
        val route = (ModelPolicyResolver.resolve("BUG_FIX", listOf(policy())) as ModelPolicyResolver.Resolution.Resolved).route
        val d = ProviderRouteGuardian.next("BUG_FIX", route,
            ProviderRouteGuardian.Attempt(route.identity, statusCode = 429, streamedPartially = true), emptyList(), nowMs = 0, attemptCount = 1)
        assertTrue(d is ProviderRouteGuardian.Decision.DoNotRetry)
    }

    @Test fun exhaustionWaitsForUserWithExactReport() {
        val route = (ModelPolicyResolver.resolve("BUG_FIX", listOf(policy())) as ModelPolicyResolver.Resolution.Resolved).route
        val d = ProviderRouteGuardian.next("BUG_FIX", route,
            ProviderRouteGuardian.Attempt(route.identity, statusCode = 429), emptyList(), nowMs = 0, attemptCount = 1)
        assertTrue(d is ProviderRouteGuardian.Decision.WaitAllRoutesExhausted)
        val report = (d as ProviderRouteGuardian.Decision.WaitAllRoutesExhausted).report
        assertEquals("BUG_FIX", report.taskType)
        // the exact route label: identity triple + route id + opaque account label (§49.2)
        assertEquals("OPENCODE/nvidia/nvidia/llama-3.3-70b (route route-a) via account-a", report.requiredModel)
        assertTrue(report.routes.single().contains("UNKNOWN")) // honest: nothing observed yet
        assertTrue(report.userAction.contains("SAME model"))
    }

    @Test fun retryAfterIsHonoredAndCap402IsNotTransient() {
        val route = (ModelPolicyResolver.resolve("BUG_FIX", listOf(policy(sameModelRoutes = listOf(routeB())))) as ModelPolicyResolver.Resolution.Resolved).route
        // both routes observed rate-limited with a future reset: no early retry, exhausted report
        val obs = listOf(
            ProviderRouteObservation(routeId = routeA().routeId, agentKind = "OPENCODE", providerModelId = route.identity.providerModelId, status = RouteStatus.RATE_LIMITED, retryAfter = 60_000),
            ProviderRouteObservation(routeId = routeB().routeId, agentKind = "OPENCODE", providerModelId = route.identity.providerModelId, status = RouteStatus.QUOTA_EXHAUSTED, retryAfter = 90_000))
        val d = ProviderRouteGuardian.next("BUG_FIX", route,
            ProviderRouteGuardian.Attempt(route.identity, statusCode = 429, retryAfterMs = 30_000), obs, nowMs = 1_000, attemptCount = 1)
        assertTrue(d is ProviderRouteGuardian.Decision.WaitAllRoutesExhausted)
        val lines = (d as ProviderRouteGuardian.Decision.WaitAllRoutesExhausted).report.routes
        assertTrue(lines[0].contains("RATE_LIMITED"))
        assertTrue(lines[1].contains("QUOTA_EXHAUSTED"))
        // a 402 spend-cap classifies as quota-exhausted, a hard class — never a cooldown rotation
        assertEquals(ProviderRouteGuardian.Failure.NON_TRANSIENT, ProviderRouteGuardian.classify(ProviderRouteGuardian.Attempt(route.identity, statusCode = 402)))
        assertEquals(ProviderRouteGuardian.Failure.RATE_LIMITED, ProviderRouteGuardian.classify(ProviderRouteGuardian.Attempt(route.identity, statusCode = 429)))
    }

    @Test fun reportsContainNoSecretMaterial() {
        val route = (ModelPolicyResolver.resolve("BUG_FIX", listOf(policy())) as ModelPolicyResolver.Resolution.Resolved).route
        val d = ProviderRouteGuardian.next("BUG_FIX", route,
            ProviderRouteGuardian.Attempt(route.identity, statusCode = 429, errorMessage = "Bearer sk-secret-12345 leaked in an upstream body"), emptyList(), nowMs = 0, attemptCount = 1)
        val text = when (d) {
            is ProviderRouteGuardian.Decision.WaitAllRoutesExhausted -> d.report.routes.joinToString() + d.report.userAction
            else -> d.toString()
        }
        assertFalse("route reports carry labels, never credential material", text.contains("sk-secret"))
        assertTrue(text.contains("account-a")) // the opaque route label stays visible for the user (§49.2)
    }
}

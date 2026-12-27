package ai.antigem.data.engineering

import ai.antigem.data.engineering.environment.CapabilityPackRegistry
import ai.antigem.data.engineering.environment.DeclaredPackHealthProbe
import ai.antigem.data.engineering.environment.EnvironmentPackCoordinator
import ai.antigem.data.engineering.environment.PackStates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * P10 acceptance (spec P10): registry of declared packs; install only the selected packs;
 * remote-only packs are honestly labeled REMOTE_ONLY; preflight blocks unknown/duplicate/
 * remote-only selections; uninstall is safe.
 */
class EnvironmentPackCoordinatorTest {

    @Before fun reset() { CapabilityPackRegistry.reset() }

    @Test fun registryDeclaresPacksAndFindsThem() {
        assertNotNull(CapabilityPackRegistry.find("postman"))
        assertNotNull(CapabilityPackRegistry.find("k6"))
        assertNotNull(CapabilityPackRegistry.find("semgrep"))
        assertNull(CapabilityPackRegistry.find("nope"))
    }

    @Test fun installOnlySelected() {
        val sel = listOf("postman")
        val pre = EnvironmentPackCoordinator.preflight(sel)
        assertTrue(pre.ok)
        val res = EnvironmentPackCoordinator.install(sel).getOrThrow()
        assertEquals(sel, res)
        assertTrue(CapabilityPackRegistry.isInstalled("postman"))
        assertFalse(CapabilityPackRegistry.isInstalled("k6"))
        assertFalse(CapabilityPackRegistry.isInstalled("semgrep"))
    }

    @Test fun preflightRejectsUnknownDuplicateAndRemoteOnly() {
        assertFalse(EnvironmentPackCoordinator.preflight(listOf("nope")).ok)
        assertFalse(EnvironmentPackCoordinator.preflight(listOf("postman", "postman")).ok)
        assertFalse(EnvironmentPackCoordinator.preflight(listOf("semgrep")).ok)
    }

    @Test fun installFailsOnPreflightProblems() {
        assertTrue(EnvironmentPackCoordinator.install(listOf("nope")).isFailure)
        assertTrue(EnvironmentPackCoordinator.install(listOf("postman", "postman")).isFailure)
        assertTrue(EnvironmentPackCoordinator.install(listOf("semgrep")).isFailure)
    }

    @Test fun remoteOnlyPackIsLabeledRemoteOnly() {
        val semgrep = CapabilityPackRegistry.find("semgrep")!!
        val h = DeclaredPackHealthProbe.check(semgrep)
        assertEquals(PackStates.REMOTE_ONLY, h.state)
        assertFalse(h.verified)
        val postman = CapabilityPackRegistry.find("postman")!!
        val h2 = DeclaredPackHealthProbe.check(postman)
        assertEquals(PackStates.READY, h2.state)
        assertTrue(h2.verified)
    }

    @Test fun registryInstallRefusesRemoteOnly() {
        val res = CapabilityPackRegistry.install("semgrep")
        assertTrue(res.isFailure)
        assertFalse(CapabilityPackRegistry.isInstalled("semgrep"))
    }

    @Test fun uninstallIsSafe() {
        EnvironmentPackCoordinator.install(listOf("postman")).getOrThrow()
        assertTrue(EnvironmentPackCoordinator.uninstall(listOf("postman", "k6")))
        assertFalse(CapabilityPackRegistry.isInstalled("postman"))
    }
}

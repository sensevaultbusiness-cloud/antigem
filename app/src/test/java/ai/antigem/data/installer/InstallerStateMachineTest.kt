package ai.antigem.data.installer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstallerStateMachineTest {

    @Test
    fun notInstalledGoesToChecking() {
        assertEquals(CHECKING, advanceInstallerState(InstallerState.NOT_INSTALLED, "CHECKING"))
    }

    @Test
    fun checkingGoesToNeedsAuthOrDownloading() {
        assertEquals(NEEDS_AUTH, advanceInstallerState(InstallerState.CHECKING, "NEEDS_AUTH"))
        assertEquals(DOWNLOADING, advanceInstallerState(InstallerState.CHECKING, "DOWNLOADING"))
    }

    @Test
    fun invalidTransitionIsNull() {
        assertNull(advanceInstallerState(InstallerState.NOT_INSTALLED, "DOWNLOADING"))
    }

    @Test
    fun terminalFailureStateHasNoTransitions() {
        assertNull(advanceInstallerState(FAILED, "CHECKING"))
    }

    @Test
    fun fullLifecycleAdvances() {
        var s = advanceInstallerState(InstallerState.NOT_INSTALLED, "CHECKING")!!
        s = advanceInstallerState(s, "NEEDS_AUTH")!!
        s = advanceInstallerState(s, "DOWNLOADING")!!
        s = advanceInstallerState(s, "VERIFYING")!!
        s = advanceInstallerState(s, "INSTALLING")!!
        s = advanceInstallerState(s, "CONFIGURING")!!
        s = advanceInstallerState(s, "CONNECTING")!!
        s = advanceInstallerState(s, "HEALTH_CHECK")!!
        assertEquals(InstallerState.INSTALLED, advanceInstallerState(s, "INSTALLED"))
    }
}

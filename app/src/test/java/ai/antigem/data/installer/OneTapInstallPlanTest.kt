package ai.antigem.data.installer

import org.junit.Assert.assertEquals
import org.junit.Test

class OneTapInstallPlanTest {

    @Test
    fun defaultPhasesAreSix() {
        assertEquals(6, DEFAULT_ONE_TAP_INSTALL_PHASES.size)
    }
}

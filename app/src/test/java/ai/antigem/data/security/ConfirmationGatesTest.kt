package ai.antigem.data.security

import org.junit.Assert.assertFalse
import org.junit.Test

class ConfirmationGatesTest {

    @Test
    fun destructiveActionsRequireConfirmation() {
        assertFalse(ConfirmationGates.confirm("delete all files"))
    }
}

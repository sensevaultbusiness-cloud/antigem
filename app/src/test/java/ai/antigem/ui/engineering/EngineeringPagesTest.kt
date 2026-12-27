package ai.antigem.ui.engineering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P12 acceptance (SPEC-0095): the navigation registry has unique stable ids across all surfaces;
 * the legacy page ids remain functional; the new Engineering page ids are present; a saved switcher
 * id that is unknown falls back to the default.
 */
class EngineeringPagesTest {

    @Test fun legacyPageIdsRemainFunctional() {
        EngineeringPages.LEGACY_IDS.forEach { assertTrue("legacy id ${it} must remain", EngineeringPages.isKnown(it)) }
    }

    @Test fun engineeringPageIdsAreRegistered() {
        EngineeringPages.ENGINEERING_IDS.forEach { assertTrue("engineering id ${it} must be known", EngineeringPages.isKnown(it)) }
    }

    @Test fun allIdsAreUnique() {
        assertTrue(EngineeringPages.isUnique())
        assertEquals(EngineeringPages.ALL_IDS.size, EngineeringPages.ALL_IDS.toSet().size)
    }

    @Test fun unknownIdsAreRejected() {
        assertFalse(EngineeringPages.isKnown("nope"))
        assertFalse(EngineeringPages.isKnown(""))
    }

    @Test fun savedIdValidation() {
        assertEquals("chat", EngineeringPages.normalizeSavedId(null))
        assertEquals("chat", EngineeringPages.normalizeSavedId("nope"))
        assertEquals("run", EngineeringPages.normalizeSavedId("run"))
        assertEquals("engineering", EngineeringPages.normalizeSavedId("engineering"))
    }
}

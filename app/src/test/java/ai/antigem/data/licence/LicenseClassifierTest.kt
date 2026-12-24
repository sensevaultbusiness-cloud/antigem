package ai.antigem.data.licence

import org.junit.Assert.assertEquals
import org.junit.Test

class LicenseClassifierTest {

    @Test
    fun mitIsPermissive() {
        assertEquals(LicenseClass.PERMISSIVE_OSI, classifyLicense("MIT", null))
    }

    @Test
    fun unknownIsUnknown() {
        assertEquals(LicenseClass.UNKNOWN, classifyLicense(null, null))
        assertEquals(LicenseClass.UNKNOWN, classifyLicense("", ""))
    }

    @Test
    fun nonCommercialIsRestricted() {
        assertEquals(LicenseClass.RESTRICTED_NONCOMMERCIAL, classifyLicense("CC-BY-NC-4.0", null))
    }

    @Test
    fun openWeightsIsCustom() {
        assertEquals(LicenseClass.CUSTOM_OPEN_WEIGHTS, classifyLicense(null, "Custom Open Weights"))
    }

    @Test
    fun gatedIsGatedAccess() {
        assertEquals(LicenseClass.GATED_ACCESS, classifyLicense("custom", "Gated access"))
    }
}

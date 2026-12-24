package ai.antigem.data.hostfit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageDestinationTest {

    @Test
    fun defaultDestinationIsAppPrivate() {
        val d = StorageDestination.defaultDestination()
        assertEquals(true, d.isAppPrivate)
    }

    @Test
    fun isSuitableOnlyForAppPrivatePrefix() {
        assertTrue(StorageDestination.isSuitableForModelWeights("<persistent app-managed prefix>/x"))
        assertFalse(StorageDestination.isSuitableForModelWeights("/sdcard/x"))
        assertFalse(StorageDestination.isSuitableForModelWeights(null))
    }
}

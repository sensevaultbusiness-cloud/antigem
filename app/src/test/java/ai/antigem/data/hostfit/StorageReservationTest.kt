package ai.antigem.data.hostfit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageReservationTest {

    @Test
    fun reserveAcceptsFittingAmount() {
        val s = StorageReservation(1000)
        assertTrue(s.reserve(700))
        assertEquals(300L, s.available())
    }

    @Test
    fun reserveRejectsOversizedAmount() {
        val s = StorageReservation(1000)
        assertFalse(s.reserve(1001))
        assertEquals(1000L, s.available())
    }

    @Test
    fun releaseFreesReservedBytes() {
        val s = StorageReservation(1000)
        assertTrue(s.reserve(400))
        s.release(400)
        assertTrue(s.reserve(1000))
        assertEquals(0L, s.available())
    }
}

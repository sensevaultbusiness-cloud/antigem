package ai.antigem.data.runtime

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortAllocatorTest {

    @Test
    fun allocateReturnsDynamicLoopbackPorts() {
        val a = LoopbackPortAllocator.allocate()
        val b = LoopbackPortAllocator.allocate()
        assertTrue(a in 1..65535)
        assertTrue(b in 1..65535)
        assertNotEquals(a, b)
        LoopbackPortAllocator.release(a)
        LoopbackPortAllocator.release(b)
    }
}

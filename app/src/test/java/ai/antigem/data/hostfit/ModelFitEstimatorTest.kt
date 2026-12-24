package ai.antigem.data.hostfit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelFitEstimatorTest {

    private val host = HostProfile(
        os = "linux",
        version = "6.1",
        cpuArchitecture = "x86_64",
        coreCount = 8,
        availableRamMb = 8192,
        freeStorageMb = 100000,
        supportedBackends = listOf("CPU")
    )

    private fun spec(fileSizeMb: Long) = ModelMemorySpec(
        fileSizeMb = fileSizeMb,
        layers = 1,
        kvHeads = 1,
        headDim = 1,
        contextLength = 1,
        batchSize = 1,
        dtypeBits = 32
    )

    @Test
    fun kvCacheEstimateIsZeroForTinySpec() {
        val s = spec(100)
        assertEquals(0L, ModelFitEstimator.kvCacheEstimateMb(s))
    }

    @Test
    fun smallModelFits() {
        val e = ModelFitEstimator.estimate(spec(100), host)
        assertEquals(FitStatus.FITS, e.status)
        assertTrue(ModelFitEstimator.canFit(spec(100), host))
    }

    @Test
    fun largeModelDoesNotFit() {
        val e = ModelFitEstimator.estimate(spec(100000), host)
        assertEquals(FitStatus.NOT_FIT, e.status)
        assertTrue(!ModelFitEstimator.canFit(spec(100000), host))
    }
}

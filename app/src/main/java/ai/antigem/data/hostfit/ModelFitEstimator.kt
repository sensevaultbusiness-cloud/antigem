package ai.antigem.data.hostfit

/**
 * Model fit estimator (spec Feature G §8.2).
 *
 * Estimates required resident weights plus KV cache, runtime workspace and an OS headroom margin.
 */
data class ModelMemorySpec(
    val fileSizeMb: Long,
    val layers: Int,
    val kvHeads: Int,
    val headDim: Int,
    val contextLength: Int,
    val batchSize: Int,
    val dtypeBits: Int
)

data class FitEstimate(
    val kvCacheMb: Long,
    val workspaceMb: Long,
    val totalRequiredMb: Long,
    val status: FitStatus
)

enum class FitStatus { FITS, CONDITIONAL, NOT_FIT }

object ModelFitEstimator {
    const val RAM_HEADROOM_MARGIN_Mb = 512L
    const val WORKSPACE_Mb = 256L

    fun dtypeBytes(dtypeBits: Int): Long = when (dtypeBits) {
        32 -> 4L
        16 -> 2L
        else -> 1L
    }

    /** KV cache estimate: layers * kvHeads * headDim * contextLength elements, batch-multiplied. */
    fun kvCacheEstimateMb(spec: ModelMemorySpec): Long {
        val elements = spec.layers.toLong() * spec.kvHeads.toLong() * spec.headDim.toLong() * spec.contextLength.toLong() * spec.batchSize.toLong()
        return elements * dtypeBytes(spec.dtypeBits) / (1024L * 1024L)
    }

    fun estimate(spec: ModelMemorySpec, host: HostProfile): FitEstimate {
        val kv = kvCacheEstimateMb(spec)
        val total = spec.fileSizeMb + kv + WORKSPACE_Mb + RAM_HEADROOM_MARGIN_Mb
        val status = when {
            total <= host.availableRamMb - RAM_HEADROOM_MARGIN_Mb -> FitStatus.FITS
            total <= host.availableRamMb -> FitStatus.CONDITIONAL
            else -> FitStatus.NOT_FIT
        }
        return FitEstimate(kvCacheMb = kv, workspaceMb = WORKSPACE_Mb, totalRequiredMb = total, status = status)
    }

    fun canFit(spec: ModelMemorySpec, host: HostProfile): Boolean =
        estimate(spec, host).status == FitStatus.FITS
}

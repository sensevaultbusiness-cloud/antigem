package ai.antigem.data.hostfit

/**
 * Host profile (spec Feature G §8.1).
 *
 * Collects only what is actually available on the host.
 */
data class HostProfile(
    val os: String,
    val version: String,
    val cpuArchitecture: String,
    val coreCount: Int,
    val availableRamMb: Long,
    val freeStorageMb: Long,
    val supportedBackends: List<String>
)

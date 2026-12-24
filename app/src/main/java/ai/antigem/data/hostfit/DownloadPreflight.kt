package ai.antigem.data.hostfit

import ai.antigem.data.licence.LicenseClass

/**
 * Download preflight (spec Feature G §8.4).
 *
 * Collected before a download; no download begins until the user confirms the selected model files/variant.
 */
data class DownloadPreflight(
    val artifactTotalBytes: Long,
    val optionalExtraBytes: Long,
    val freeStorageBytes: Long,
    val temporarySpaceBytes: Long,
    val expectedMemoryMb: Long,
    val selectedRuntime: String?,
    val runtimeDownloadSizeBytes: Long?,
    val licence: LicenseClass?,
    val gated: Boolean,
    val hostIsLocal: Boolean,
    val resumeSupported: Boolean,
    val userConfirmed: Boolean = false
)

fun buildDownloadPreflight(
    artifactTotalBytes: Long,
    optionalExtraBytes: Long,
    freeStorageBytes: Long,
    temporarySpaceBytes: Long,
    expectedMemoryMb: Long,
    selectedRuntime: String?,
    runtimeDownloadSizeBytes: Long?,
    licence: LicenseClass?,
    gated: Boolean,
    hostIsLocal: Boolean,
    resumeSupported: Boolean
): DownloadPreflight = DownloadPreflight(
    artifactTotalBytes = artifactTotalBytes,
    optionalExtraBytes = optionalExtraBytes,
    freeStorageBytes = freeStorageBytes,
    temporarySpaceBytes = temporarySpaceBytes,
    expectedMemoryMb = expectedMemoryMb,
    selectedRuntime = selectedRuntime,
    runtimeDownloadSizeBytes = runtimeDownloadSizeBytes,
    licence = licence,
    gated = gated,
    hostIsLocal = hostIsLocal,
    resumeSupported = resumeSupported
)

/** A download may begin only after user confirmation and enough free storage for selected + temporary space. */
fun canBeginDownload(p: DownloadPreflight): Boolean {
    if (!p.userConfirmed) return false
    val needed = p.artifactTotalBytes + p.optionalExtraBytes
    return needed <= p.freeStorageBytes - p.temporarySpaceBytes
}

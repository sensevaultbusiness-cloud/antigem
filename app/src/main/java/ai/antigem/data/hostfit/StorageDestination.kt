package ai.antigem.data.hostfit

/**
 * Storage destination policy (spec Feature G §8.3).
 *
 * The canonical default is AntiGem's persistent HOME/PREFIX (app-managed prefix).
 * User-selected directories are allowed only if provided; external shared storage is
 * not suitable for executable runtime binaries by default.
 */
data class StorageDestination(
    val path: String,
    val isAppPrivate: Boolean
)

object StorageDestination {
    fun defaultDestination(): StorageDestination =
        StorageDestination(path = "<persistent app-managed prefix>", isAppPrivate = true)

    fun isSuitableForModelWeights(dir: String?): Boolean {
        if (dir == null) return false
        return dir.startsWith("<persistent app-managed prefix>")
    }
}

package ai.antigem.data.hostfit

/**
 * Reserves download/model storage bytes before a download/install starts.
 * The limit is the free storage available at the chosen model directory;
 * reserving the selected total plus the temporary `.part` space makes an
 * oversized selection fail up front instead of mid-download (spec G.8.2,
 * G-H.9 "storage reservation").
 */
class StorageReservation(private val limit: Long) {

    private var used = 0L

    /** Reserves `required` bytes; false when it does not fit. */
    fun reserve(required: Long): Boolean {
        if (required < 0 || required > available()) return false
        used += required
        return true
    }

    /** Releases previously reserved bytes. */
    fun release(required: Long) {
        require(required in 0..used)
        used -= required
    }

    /** Bytes still available under the limit. */
    fun available(): Long = limit - used
}

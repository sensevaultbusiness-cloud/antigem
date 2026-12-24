package ai.antigem.data.security

/**
 * Artifact and repository safety (spec Feature G §10.3).
 *
 * - HTTPS only by default.
 * - SSRF blocked: localhost, loopback, private/link-local/link-local ranges, cloud metadata.
 * - Path traversal and zip-slip blocked.
 * - Checksum verification; null when no expected hash is available.
 */
object ArtifactSafety {

    private val HOST_RE = Regex("^(?:https?://)?([^/?#:]+)")

    fun isAllowedHttpUrl(url: String?): Boolean {
        if (url == null) return false
        return url.startsWith("https://")
    }

    fun isBlockedSsrfUrl(url: String?): Boolean {
        if (url == null) return true
        val host = extractHost(url) ?: return true
        val h = host.lowercase()
        if (h == "localhost" || h == "::1") return true
        if (h == "0.0.0.0") return true
        if (h.startsWith("127.")) return true
        if (h.startsWith("10.")) return true
        if (h.startsWith("192.168.")) return true
        if (h.startsWith("172.16.") || h.startsWith("172.17.") || h.startsWith("172.18.") || h.startsWith("172.19.")) return true
        if (h.startsWith("169.254.")) return true
        if (h.contains("metadata.google")) return true
        return false
    }

    private fun extractHost(url: String): String? {
        val m = HOST_RE.find(url) ?: return null
        return m.groupValues[1]
    }

    fun normalizeArtifactPath(path: String?): String? {
        if (path == null) return null
        val p = path.replace("\\", "/")
        if (p.isEmpty() || p.startsWith("/")) return null
        val stack = mutableListOf<String>()
        for (part in p.split("/")) {
            when (part) {
                "", "." -> {}
                ".." -> if (stack.isNotEmpty()) stack.removeAt(stack.size - 1) else return null
                else -> stack.add(part)
            }
        }
        return stack.joinToString("/")
    }

    fun isZipSlipSafe(names: List<String>): Boolean {
        for (n in names) {
            if (normalizeArtifactPath(n) == null) return false
        }
        return true
    }

    fun verifyChecksum(expectedSha256: String?, actualSha256: String): Boolean? {
        if (expectedSha256 == null || expectedSha256.isBlank()) return null
        return expectedSha256.equals(actualSha256, ignoreCase = true)
    }
}

package ai.antigem.data.security

import java.security.SecureRandom

/**
 * Runtime server security (spec Feature G §10.4).
 *
 * Local inference servers bind to loopback by default, use a local auth token,
 * and log only safe fields by default (raw prompts/responses require an explicit opt-in).
 */
object RuntimeServerSecurity {

    fun isLoopbackBind(url: String?): Boolean {
        if (url == null) return false
        val host = extractHost(url) ?: return false
        return host == "127.0.0.1" || host == "localhost" || host == "::1"
    }

    private fun extractHost(url: String): String? {
        val m = Regex("^(?:https?://)?([^/?#:]+)").find(url) ?: return null
        return m.groupValues[1]
    }

    fun generateLocalAuthToken(): String {
        val rnd = SecureRandom()
        val sb = StringBuilder()
        repeat(32) {
            sb.append(rnd.nextInt(256).toString(16).padStart(2, '0'))
        }
        return sb.toString()
    }
}

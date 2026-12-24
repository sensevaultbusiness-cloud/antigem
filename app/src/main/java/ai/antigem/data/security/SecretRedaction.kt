package ai.antigem.data.security

/**
 * Redaction helpers (spec Feature F): API keys, Authorization headers,
 * cookies, OAuth codes and token-like query parameters must never
 * reach logs, crash reports or exported configs.
 */
object SecretRedaction {

    private val VALUE_PATTERNS = listOf(
        Regex("(?i)(api[_-]?key\\s*[:=]\\s*\"?)[^\"\\s,]+"),
        Regex("(?i)(token\\s*[:=]\\s*\"?)[^\"\\s,]+"),
        Regex("(?i)(secret\\s*[:=]\\s*\"?)[^\"\\s,]+"),
        // "Authorization: Bearer <token>" is redacted as one value.
        Regex("(?i)(authorization\\s*[:=]\\s*)\\s*bearer\\s+[A-Za-z0-9._~+/=-]+"),
        Regex("(?i)(authorization\\s*[:=]\\s*\"?)[^\"\\s,]+"),
        Regex("(?i)(bearer\\s+)[A-Za-z0-9._~+/=-]+"),
        Regex("(?i)(cookie\\s*[:=]\\s*\"?)[^\"\\s,]+"),
        Regex("(?i)(code\\s*[:=]\\s*\"?)[^\"\\s,]+")
    )

    /** Redact token-like values in a free text. */
    fun redact(text: String): String {
        var out = text
        for (p in VALUE_PATTERNS) out = p.replace(out) { m -> m.groupValues[1] + "[redacted]" }
        return out
    }

    /** Redact token-like query parameters from a URL. */
    fun redactUrl(url: String): String {
        val re = Regex("([?&])(api_key|token|access_token|refresh_token|client_secret|code)=([^&#]*)")
        return re.replace(url) { m -> m.groupValues[1] + m.groupValues[2] + "=***" }
    }
}

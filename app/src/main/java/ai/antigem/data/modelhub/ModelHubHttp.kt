package ai.antigem.data.modelhub

/**
 * Injectable HTTP transport shared by provider model-list discovery
 * (`data/agent/claude/HttpModelListDiscoverer`): contract tests inject a fake
 * transport, production code passes null and uses its own HTTP stack.
 */
interface HttpTransport {
    /** Performs one exchange; never throws for HTTP-level outcomes — a failed call is [HttpExchangeResult] with an error. */
    fun execute(request: HttpExchange): HttpExchangeResult
}

class HttpExchange(
    val method: String = "GET",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val timeoutMs: Int = 15_000
)

class HttpExchangeResult(
    val statusCode: Int,
    val headers: Map<String, String> = emptyMap(),
    val body: String?,
    val error: String? = null
) {
    val isSuccess: Boolean get() = statusCode in 200..299
}

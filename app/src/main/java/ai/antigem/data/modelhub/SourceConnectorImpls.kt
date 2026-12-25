package ai.antigem.data.modelhub

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Concrete source connectors (spec Feature G §4.1–§4.6, §G-H.7).
 *
 * Every connector talks to its source's official API through an injectable [HttpTransport]
 * (production: [UrlHttpTransport]); no model list, size, hash or date is hard-coded. Values the
 * source does not provide stay unknown. A connector that cannot offer a capability records the
 * limitation in [AbstractSourceConnector.lastError] instead of fabricating results (spec §15.1).
 */

private val CONNECTOR_JSON = Json { ignoreUnknownKeys = true; isLenient = true }
private val REPO_ID = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*(?:/[A-Za-z0-9][A-Za-z0-9._-]*)?$")

/** Shared JSON helpers over the official API payloads. */
private fun JsonObject?.s(key: String): String? = (this?.get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject?.n(key: String): Long? = (this?.get(key) as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
private fun JsonObject?.b(key: String): Boolean? = (this?.get(key) as? JsonPrimitive)?.booleanOrNull
private fun JsonObject?.a(key: String): JsonArray? = this?.get(key) as? JsonArray
private fun JsonArray?.objs(): List<JsonObject> = this?.mapNotNull { it as? JsonObject } ?: emptyList()

/**
 * Base for the API-backed connectors: enable/disable, credential handling (never echoed) and the
 * [lastError] source-status channel. Network calls run on [Dispatchers.IO].
 */
abstract class AbstractSourceConnector(
    override val id: String,
    override val name: String,
    private val transport: HttpTransport
) : ModelSourceConnector {

    /** The last source-level error or limitation message (null when the last call was clean). */
    var lastError: String? = null
        protected set

    private val enabledIds = mutableSetOf<String>()
    private val credentials = mutableMapOf<String, SourceCredentials>()
    private val domainCredentials = mutableMapOf<String, SourceCredentials>()
    private val cache = ApiCache()

    /** One GET, cached per URL (the cache keeps headers: pagination cursors live in them). */
    protected suspend fun get(url: String, headers: Map<String, String> = emptyMap(), cacheable: Boolean = true): HttpExchangeResult =
        withContext(Dispatchers.IO) {
            if (cacheable) cache.get(url)?.let { return@withContext it }
            val res = transport.execute(HttpExchange(url = url, headers = headers))
            if (cacheable && res.isSuccess) cache.put(url, res)
            res
        }

    override suspend fun enable() {
        enabledIds.add(id)
    }

    override suspend fun disable() {
        enabledIds.remove(id)
    }

    fun isEnabled(): Boolean = enabledIds.contains(id)

    override suspend fun auth(credentials: SourceCredentials) {
        this.credentials[credentials.token ?: credentials.login ?: ""] = credentials
        credentials.domain?.let { domainCredentials[it] = credentials }
    }

    /** Stored credentials (for tests and diagnostics); production code never logs them. */
    fun storedCredentials(): List<SourceCredentials> = credentials.values.toList()

    /**
     * Credentials stored for one owning service domain (spec §4.2: ModelScope
     * tokens are scoped to modelscope.cn vs modelscope.ai and never mixed).
     */
    fun storedCredentialsFor(domain: String?): List<SourceCredentials> {
        if (domain == null) return storedCredentials()
        return domainCredentials.filterValues { it.domain == domain }.values.toList()
    }

    override suspend fun refresh() {
        cache.clear()
    }
}

/** Maps a source licence identifier to a conservative class (spec §10.1: classify only when supported). */
internal fun licenseClassOf(licenseId: String?, gated: Boolean): LicenseClass = when {
    licenseId == null && gated -> LicenseClass.GATED_ACCESS
    licenseId == null -> LicenseClass.UNKNOWN
    licenseId.equals("mit", true) || licenseId.startsWith("apache-2", true) ||
        licenseId.startsWith("bsd-", true) || licenseId.equals("isc", true) -> LicenseClass.PERMISSIVE
    licenseId.contains("nc", true) || licenseId.contains("noncommercial", true) -> LicenseClass.RESTRICTED_NONCOMMERCIAL
    licenseId.contains("research", true) || licenseId.equals("rrl", true) -> LicenseClass.RESEARCH_ONLY
    else -> LicenseClass.CUSTOM_OPEN_WEIGHTS
}

/** A file extension → artifact format mapping (spec §5.2); unknown stays "other". */
internal fun formatOf(path: String): String = when {
    path.endsWith(".gguf", true) -> "GGUF"
    path.endsWith(".safetensors", true) -> "safetensors"
    path.endsWith(".litertlm", true) -> "litertlm"
    path.endsWith(".onnx", true) -> "ONNX"
    path.endsWith(".npz", true) -> "MLX weights"
    path.endsWith(".mlc", true) || path.endsWith(".mlcbb", true) -> "MLC package"
    path.endsWith(".tar", true) || path.endsWith(".tar.gz", true) || path.endsWith(".tgz", true) || path.endsWith(".zip", true) -> "archive"
    else -> "other"
}

/** Hugging Face Hub — primary universal source (spec §4.1). */
open class HuggingFaceSourceConnector(
    transport: HttpTransport = UrlHttpTransport,
    /** Fixed author filter: the Unsloth catalog connector is the official unsloth organization (spec §4.3). */
    private val fixedAuthor: String? = null
) : AbstractSourceConnector(
    id = if (fixedAuthor == null) "huggingface" else "unsloth",
    name = if (fixedAuthor == null) "Hugging Face Hub" else "Unsloth Model Catalog",
    transport = transport
) {

    private val api = "https://huggingface.co/api"

    private fun headers(): Map<String, String> {
        val token = storedCredentials().firstOrNull()?.token ?: return emptyMap()
        return mapOf("Authorization" to "Bearer $token")
    }

    /**
     * One search page through the Hub's Link-header cursor pagination (rel="next"). Page N walks
     * N−1 cursors first; the 50-hop traversal bound keeps one deep page from chaining unbounded
     * requests — it bounds this call's traversal, not the catalog (spec §0.4, §11.2).
     */
    private suspend fun searchPage(query: String?, author: String?, sort: String?, direction: String?, pageSize: Int, page: Int): List<JsonObject> {
        var cursor: String? = null
        val hops = page.coerceIn(1, 50)
        repeat(hops) { i ->
            val url = buildString {
                append("$api/models?limit=").append(pageSize.coerceIn(1, 100)).append("&full=false")
                if (!query.isNullOrBlank()) append("&search=").append(java.net.URLEncoder.encode(query, "UTF-8"))
                val a = author ?: fixedAuthor
                if (!a.isNullOrBlank()) append("&author=").append(java.net.URLEncoder.encode(a, "UTF-8"))
                if (!sort.isNullOrBlank()) append("&sort=").append(java.net.URLEncoder.encode(sort, "UTF-8"))
                if (!direction.isNullOrBlank()) append("&direction=").append(direction)
                if (cursor != null) append("&cursor=").append(java.net.URLEncoder.encode(cursor!!, "UTF-8"))
            }
            val res = get(url, headers(), cacheable = cursor == null)
            if (!res.isSuccess || res.body == null) {
                lastError = "Hugging Face search failed (HTTP ${res.statusCode}${res.error?.let { ": $it" } ?: ""})"
                return emptyList()
            }
            val items = (CONNECTOR_JSON.parseToJsonElement(res.body) as? JsonArray).objs()
            if (i == hops - 1) return items
            cursor = nextCursor(res.headers) ?: return emptyList()
        }
        return emptyList()
    }

    /** Extracts the next-page cursor from a Link header (`<...cursor=...>; rel="next"`). */
    internal fun nextCursor(headers: Map<String, String>): String? {
        val link = headers.entries.firstOrNull { it.key.equals("link", true) }?.value ?: return null
        val m = Regex("<([^>]*cursor=[^>]*)>;\\s*rel=\"next\"").find(link) ?: return null
        val cursorParam = m.groupValues[1].split("cursor=").lastOrNull() ?: return null
        return java.net.URLDecoder.decode(cursorParam, "UTF-8")
    }

    override suspend fun search(
        query: String?,
        filters: Map<String, Any?>,
        sort: String?,
        page: Int,
        pageSize: Int
    ): List<CanonicalModel> {
        lastError = null
        val author = (filters["author"] as? String)?.takeIf { it.isNotBlank() }
        val (hfSort, direction) = when (sort) {
            "downloads" -> "downloads" to "-1"
            "likes" -> "likes" to "-1"
            "lastModified" -> "lastModified" to "-1"
            else -> null to null
        }
        return searchPage(query, author, hfSort, direction, pageSize, page).map { it.toModel() }
    }

    override suspend fun modelDetails(repoId: String, revision: String?): CanonicalModel? {
        lastError = null
        if (!REPO_ID.matches(repoId)) return null
        val res = get("$api/models/$repoId", headers())
        if (res.statusCode == 404) return null
        if (!res.isSuccess || res.body == null) {
            lastError = "Hugging Face model details failed (HTTP ${res.statusCode}${res.error?.let { ": $it" } ?: ""})"
            return null
        }
        return (CONNECTOR_JSON.parseToJsonElement(res.body) as? JsonObject)?.toModel()
    }

    /** The repository file tree for a revision, following the tree API's cursor pagination. */
    override suspend fun repositoryFiles(repoId: String, revision: String?): List<ArtifactVariant> {
        lastError = null
        if (!REPO_ID.matches(repoId)) return emptyList()
        val rev = revision ?: modelDetails(repoId, null)?.sourceRevision ?: "main"
        val out = mutableListOf<ArtifactVariant>()
        var cursor: String? = null
        do {
            val url = buildString {
                append("$api/models/$repoId/tree/$rev?recursive=true")
                if (cursor != null) append("&cursor=").append(java.net.URLEncoder.encode(cursor!!, "UTF-8"))
            }
            val res = get(url, headers())
            if (res.statusCode == 404) {
                lastError = "repository $repoId has no revision $rev"
                return emptyList()
            }
            if (!res.isSuccess || res.body == null) {
                lastError = "Hugging Face file tree failed (HTTP ${res.statusCode}${res.error?.let { ": $it" } ?: ""})"
                return emptyList()
            }
            for (entry in (CONNECTOR_JSON.parseToJsonElement(res.body) as? JsonArray).objs()) {
                if (entry.s("type") != "file") continue
                val path = entry.s("path") ?: continue
                val lfs = entry["lfs"] as? JsonObject
                out.add(
                    ArtifactVariant(
                        id = "$repoId/$path",
                        repoId = repoId,
                        filePath = path,
                        fileFormat = formatOf(path),
                        sizeBytes = (lfs?.n("size") ?: entry.n("size")) ?: 0L,
                        revision = rev,
                        sha256 = lfs?.s("oid"),
                        urlProvider = if (fixedAuthor == null) "huggingface" else "unsloth"
                    )
                )
            }
            cursor = nextCursor(res.headers)
        } while (cursor != null)
        return out
    }

    override suspend fun resolveArtifact(repoId: String, filePath: String, revision: String?): ArtifactVariant? =
        repositoryFiles(repoId, revision).firstOrNull { it.filePath == filePath }

    /** The file's download URL at download time (spec §5.2): the Hub resolve route for the pinned revision. */
    override fun downloadUrl(repoId: String, filePath: String, revision: String?): String {
        val rev = revision ?: "main"
        return "https://huggingface.co/$repoId/resolve/$rev/$filePath"
    }

    private fun JsonObject.toModel(): CanonicalModel {
        val repoId = s("id") ?: s("modelId") ?: ""
        val author = s("author") ?: repoId.substringBefore('/', "")
        val tags = a("tags")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
        val license = tags.firstOrNull { it.startsWith("license:", true) }?.substringAfter("license:")
        val gated = b("gated") ?: (s("gated")?.let { it != "false" } ?: false)
        val pipeline = s("pipeline_tag")
        return CanonicalModel(
            canonicalFamilyId = repoId.substringAfter('/').substringBefore('-'),
            sourceId = if (fixedAuthor == null) "huggingface" else "unsloth",
            sourceRepositoryId = repoId,
            modelName = repoId.substringAfterLast('/'),
            publisher = author,
            sourceFetchedAt = java.time.Instant.now().toString(),
            sourceRevision = s("sha"),
            modelCardUrl = if (repoId.isNotBlank()) "https://huggingface.co/$repoId" else null,
            licenseId = license,
            licenseClass = licenseClassOf(license, gated),
            gated = gated,
            authRequired = gated,
            modalities = when {
                pipeline?.contains("image") == true -> listOf("text", "image")
                pipeline?.contains("audio") == true -> listOf("text", "audio")
                pipeline?.contains("embedding") == true -> listOf("embeddings")
                else -> listOf("text")
            },
            tasks = listOfNotNull(pipeline),
            downloads = n("downloads")?.toInt(),
            likes = n("likes")?.toInt(),
            lastModified = s("lastModified"),
            provenance = if (fixedAuthor == null) "huggingface.co Hub API" else "huggingface.co Hub API (author: unsloth)",
            metadataConfidence = MetadataConfidence.HIGH
        )
    }
}

/** Unsloth Model Catalog (spec §4.3): the official unsloth organization on the Hub, resolved to its real repositories. */
class UnslothSourceConnector(transport: HttpTransport = UrlHttpTransport) :
    HuggingFaceSourceConnector(transport, "unsloth")

/** ModelScope — second major registry (spec §4.2), through its documented OpenAPI. */
class ModelScopeSourceConnector(
    transport: HttpTransport = UrlHttpTransport,
    private val domain: String = "modelscope.cn"
) : AbstractSourceConnector(id = "modelscope", name = "ModelScope", transport = transport) {

    /** The documented page size has a maximum of 50 (spec §4.2). */
    private val maxPageSize = 50
    private val api = "https://$domain/openapi/v1"

    /** Only the token stored for this connector's own domain is ever sent (spec §4.2, §10.2). */
    private fun headers(): Map<String, String> =
        storedCredentialsFor(domain).firstOrNull()?.token?.let { mapOf("Authorization" to "Bearer $it") } ?: emptyMap()

    /**
     * ModelScope credentials must declare their domain (modelscope.cn or
     * modelscope.ai); tokens are never shared across domains (spec §4.2).
     */
    override suspend fun auth(credentials: SourceCredentials) {
        if (credentials.domain == null) {
            throw IllegalArgumentException("ModelScope credentials must declare their domain (modelscope.cn or modelscope.ai)")
        }
        super.auth(credentials)
    }

    override suspend fun search(
        query: String?,
        filters: Map<String, Any?>,
        sort: String?,
        page: Int,
        pageSize: Int
    ): List<CanonicalModel> {
        lastError = null
        val url = buildString {
            append("$api/models?page_size=").append(pageSize.coerceIn(1, maxPageSize))
            append("&page_number=").append(page.coerceIn(1, 10_000))
            if (!query.isNullOrBlank()) append("&search=").append(java.net.URLEncoder.encode(query, "UTF-8"))
            (filters["owner"] as? String)?.takeIf { it.isNotBlank() }?.let {
                append("&owner=").append(java.net.URLEncoder.encode(it, "UTF-8"))
            }
        }
        val res = get(url, headers())
        if (!res.isSuccess || res.body == null) {
            lastError = "ModelScope search failed (HTTP ${res.statusCode}${res.error?.let { ": $it" } ?: ""})"
            return emptyList()
        }
        val data = (CONNECTOR_JSON.parseToJsonElement(res.body) as? JsonObject)?.get("data") as? JsonObject
        val models = data?.a("models")
        if (models == null) {
            lastError = "ModelScope search returned no data.models list"
            return emptyList()
        }
        return models.objs().map { it.toModel() }
    }

    override suspend fun modelDetails(repoId: String, revision: String?): CanonicalModel? {
        lastError = null
        if (!REPO_ID.matches(repoId)) return null
        val res = get("$api/models/$repoId", headers())
        if (res.statusCode == 404) return null
        if (!res.isSuccess || res.body == null) {
            lastError = "ModelScope details failed (HTTP ${res.statusCode}${res.error?.let { ": $it" } ?: ""})"
            return null
        }
        return ((CONNECTOR_JSON.parseToJsonElement(res.body) as? JsonObject)?.get("data") as? JsonObject)?.toModel()
    }

    /**
     * ModelScope's documented OpenAPI does not expose a repository file listing in this build; the
     * connector reports the limitation instead of inventing files (spec §15.1). A host runtime
     * pulls the model's files, or the user opens the model's page for its file list.
     */
    override suspend fun repositoryFiles(repoId: String, revision: String?): List<ArtifactVariant> {
        lastError = "ModelScope file listing is not available through the documented OpenAPI; open the model page for files"
        return emptyList()
    }

    override suspend fun resolveArtifact(repoId: String, filePath: String, revision: String?): ArtifactVariant? {
        lastError = "ModelScope file listing is not available through the documented OpenAPI; open the model page for files"
        return null
    }

    private fun JsonObject.toModel(): CanonicalModel {
        val repoId = s("id") ?: ""
        val license = s("license")
        val tasks = a("tasks")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
        return CanonicalModel(
            canonicalFamilyId = repoId.substringAfter('/').substringBefore('-'),
            sourceId = "modelscope",
            sourceRepositoryId = repoId,
            modelName = s("display_name") ?: repoId.substringAfterLast('/'),
            publisher = repoId.substringBefore('/', ""),
            sourceFetchedAt = java.time.Instant.now().toString(),
            description = s("description"),
            modelCardUrl = if (repoId.isNotBlank()) "https://$domain/models/$repoId" else null,
            licenseId = license,
            licenseClass = licenseClassOf(license, false),
            modalities = if (tasks.any { it.contains("audio") }) listOf("text", "audio") else listOf("text"),
            tasks = tasks,
            downloads = n("downloads")?.toInt(),
            likes = n("likes")?.toInt(),
            lastModified = s("last_modified"),
            provenance = "modelscope.$domain OpenAPI",
            metadataConfidence = MetadataConfidence.HIGH
        )
    }
}

/** Ollama Library (spec §4.4): identifier-based discovery; no public search API is documented, and none is invented. */
class OllamaSourceConnector(transport: HttpTransport = UrlHttpTransport) :
    AbstractSourceConnector(id = "ollama", name = "Ollama Library", transport = transport) {

    private val identifierPattern = Regex("^[a-z0-9][a-z0-9._-]*(?:/[a-z0-9][a-z0-9._-]*)?(?::[a-z0-9][a-z0-9._-]*)?$")

    override suspend fun search(
        query: String?,
        filters: Map<String, Any?>,
        sort: String?,
        page: Int,
        pageSize: Int
    ): List<CanonicalModel> {
        lastError = null
        val q = query?.trim()?.lowercase()
        if (q.isNullOrBlank() || !identifierPattern.matches(q)) {
            lastError = "Ollama has no documented public search API: paste an exact model identifier (e.g. llama3.2)"
            return emptyList()
        }
        val id = q.substringBefore(':')
        return listOf(
            CanonicalModel(
                canonicalFamilyId = id.substringAfter('/'),
                sourceId = "ollama",
                sourceRepositoryId = id,
                modelName = id.substringAfter('/'),
                publisher = if (id.contains('/')) id.substringBefore('/') else "Ollama Library",
                sourceFetchedAt = java.time.Instant.now().toString(),
                modelCardUrl = "https://ollama.com/library/$id",
                licenseId = null,
                licenseClass = LicenseClass.UNKNOWN,
                modalities = listOf("text"),
                tasks = listOf("chat"),
                provenance = "ollama.com/library identifier; package files are enumerated by a connected Ollama host",
                metadataConfidence = MetadataConfidence.LOW
            )
        )
    }

    override suspend fun modelDetails(repoId: String, revision: String?): CanonicalModel? {
        lastError = null
        if (!identifierPattern.matches(repoId.lowercase())) return null
        return search(repoId, emptyMap(), null, 1, 1).firstOrNull()
    }

    /**
     * An Ollama package bundles weights, template and parameters behind a host; its files are not
     * enumerated by any documented public API. The connector reports the limitation instead of
     * inventing a file list (spec §4.4, §15.1).
     */
    override suspend fun repositoryFiles(repoId: String, revision: String?): List<ArtifactVariant> {
        lastError = "Ollama package files are enumerated by a connected Ollama host (/api/show), not by a public API"
        return emptyList()
    }

    override suspend fun resolveArtifact(repoId: String, filePath: String, revision: String?): ArtifactVariant? {
        lastError = "Ollama package files are enumerated by a connected Ollama host (/api/show), not by a public API"
        return null
    }
}

/** Publisher repositories and GitHub Releases (spec §4.5): release assets of a given owner/repository. */
class GitHubReleasesSourceConnector(transport: HttpTransport = UrlHttpTransport) :
    AbstractSourceConnector(id = "github-releases", name = "GitHub Releases", transport = transport) {

    private val api = "https://api.github.com"

    private fun headers(): Map<String, String> {
        val token = storedCredentials().firstOrNull()?.token
        val h = LinkedHashMap<String, String>()
        h["Accept"] = "application/vnd.github+json"
        if (token != null) h["Authorization"] = "Bearer $token"
        return h
    }

    override suspend fun search(
        query: String?,
        filters: Map<String, Any?>,
        sort: String?,
        page: Int,
        pageSize: Int
    ): List<CanonicalModel> {
        lastError = null
        val q = query?.trim()
        if (q.isNullOrBlank() || !REPO_ID.matches(q)) {
            lastError = "GitHub Releases discovery needs an exact owner/repository (its release assets are listed)"
            return emptyList()
        }
        return listOfNotNull(modelDetails(q))
    }

    override suspend fun modelDetails(repoId: String, revision: String?): CanonicalModel? {
        lastError = null
        if (!REPO_ID.matches(repoId)) return null
        val release = latestRelease(repoId) ?: return null
        val publisher = repoId.substringBefore('/')
        return CanonicalModel(
            canonicalFamilyId = repoId.substringAfter('/'),
            sourceId = "github-releases",
            sourceRepositoryId = repoId,
            modelName = repoId.substringAfter('/'),
            publisher = publisher,
            sourceFetchedAt = java.time.Instant.now().toString(),
            sourceRevision = release.s("tag_name"),
            modelCardUrl = "https://github.com/$repoId",
            licenseId = null,
            licenseClass = LicenseClass.UNKNOWN,
            modalities = listOf("text"),
            tasks = emptyList(),
            lastModified = release.s("published_at"),
            provenance = "GitHub REST API (publisher releases)",
            metadataConfidence = MetadataConfidence.MEDIUM
        )
    }

    /** The latest release's published assets with their real sizes and sha256 digests. */
    override suspend fun repositoryFiles(repoId: String, revision: String?): List<ArtifactVariant> {
        lastError = null
        val release = latestRelease(repoId) ?: return emptyList()
        val tag = release.s("tag_name")
        return release.a("assets").objs().map { asset ->
            val name = asset.s("name") ?: "asset"
            ArtifactVariant(
                id = "$repoId/$name",
                repoId = repoId,
                filePath = name,
                fileFormat = formatOf(name),
                sizeBytes = asset.n("size") ?: 0L,
                revision = tag,
                sha256 = asset.s("digest")?.removePrefix("sha256:"),
                urlProvider = "github-releases"
            )
        }
    }

    override suspend fun resolveArtifact(repoId: String, filePath: String, revision: String?): ArtifactVariant? =
        repositoryFiles(repoId, revision).firstOrNull { it.filePath == filePath }

    /** The asset's download URL at download time. */
    override fun downloadUrl(repoId: String, filePath: String, revision: String?): String =
        "https://github.com/$repoId/releases/download/${revision ?: "latest"}/$filePath"

    private suspend fun latestRelease(repoId: String): JsonObject? {
        val res = get("$api/repos/$repoId/releases?per_page=1", headers())
        if (res.statusCode == 404) return null
        if (!res.isSuccess || res.body == null) {
            lastError = "GitHub releases failed (HTTP ${res.statusCode}${res.error?.let { ": $it" } ?: ""})"
            return null
        }
        return (CONNECTOR_JSON.parseToJsonElement(res.body) as? JsonArray).objs().firstOrNull()
    }
}

/** User-added sources (spec §4.6): a validated direct https model file URL. */
class UserSourceConnector(private val transport: HttpTransport = UrlHttpTransport) :
    AbstractSourceConnector(id = "user-added", name = "User-added source", transport = transport) {

    override suspend fun search(
        query: String?,
        filters: Map<String, Any?>,
        sort: String?,
        page: Int,
        pageSize: Int
    ): List<CanonicalModel> {
        lastError = "user sources are added by URL import (a direct https model file URL), not by search"
        return emptyList()
    }

    /** [repoId] is the direct https URL of a model file; unsafe URLs are rejected (spec §4.6, §10.3). */
    override suspend fun modelDetails(repoId: String, revision: String?): CanonicalModel? {
        lastError = null
        if (!UrlSafety.isSafeRemoteHttpsUrl(repoId)) {
            lastError = "rejected unsafe URL: use an https URL on a public host (localhost, private and metadata addresses are blocked)"
            return null
        }
        val res = withContext(Dispatchers.IO) {
            transport.execute(HttpExchange(method = "HEAD", url = repoId, timeoutMs = 10_000))
        }
        if (res.statusCode == 0) {
            lastError = "the URL could not be reached (${res.error ?: "no response"})"
            return null
        }
        val length = res.headers.entries.firstOrNull { it.key.equals("content-length", true) }?.value?.toLongOrNull()
        importedSize = length?.takeIf { it > 0 } ?: 0L
        val name = repoId.substringAfterLast('/').ifBlank { "model" }
        return CanonicalModel(
            canonicalFamilyId = name.substringBefore('.'),
            sourceId = "user-added",
            sourceRepositoryId = repoId,
            modelName = name,
            publisher = "user import",
            sourceFetchedAt = java.time.Instant.now().toString(),
            modelCardUrl = repoId,
            licenseId = null,
            licenseClass = LicenseClass.UNKNOWN,
            modalities = listOf("text"),
            tasks = listOf("chat"),
            provenance = "user-added direct URL",
            metadataConfidence = MetadataConfidence.LOW
        )
    }

    /**
     * The single imported file. Its checksum is unknown until it is downloaded and hashed locally
     * (spec §9.11: "locally hashed; upstream checksum unavailable"), never claimed as publisher-verified.
     */
    override suspend fun repositoryFiles(repoId: String, revision: String?): List<ArtifactVariant> {
        lastError = null
        if (!UrlSafety.isSafeRemoteHttpsUrl(repoId)) return emptyList()
        if (importedSize <= 0L) modelDetails(repoId, revision) ?: return emptyList()
        val name = repoId.substringAfterLast('/').ifBlank { "model" }
        return listOf(
            ArtifactVariant(
                id = "user/$name",
                repoId = repoId,
                filePath = name,
                fileFormat = formatOf(name),
                sizeBytes = importedSize,
                revision = null,
                urlProvider = "user-added"
            )
        )
    }

    override suspend fun resolveArtifact(repoId: String, filePath: String, revision: String?): ArtifactVariant? =
        repositoryFiles(repoId, revision).firstOrNull { it.filePath == filePath }

    /** The imported file URL is its own download URL. */
    override fun downloadUrl(repoId: String, filePath: String, revision: String?): String = repoId

    private var importedSize: Long = 0L
}

/** The enabled-by-default connector set (spec §4.1–§4.6); a future source joins this list (spec §4.7). */
val DYNAMIC_SOURCE_CONNECTORS: List<ModelSourceConnector> = listOf(
    HuggingFaceSourceConnector(),
    ModelScopeSourceConnector(),
    UnslothSourceConnector(),
    OllamaSourceConnector(),
    GitHubReleasesSourceConnector(),
    UserSourceConnector()
)

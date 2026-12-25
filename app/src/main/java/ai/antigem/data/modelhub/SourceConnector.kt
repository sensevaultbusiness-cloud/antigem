package ai.antigem.data.modelhub

/**
 * Source connector interface (spec Feature G §4 and §4.7).
 *
 * A connector is only shown as enabled after its search/details/files/auth tests pass; failures are reported
 * at source level, never as a generic empty result set.
 */
interface ModelSourceConnector {
    val id: String
    val name: String

    /** Search; supports free text and exact repo id, filters, sort, pagination. Never returns a fixed cap. */
    suspend fun search(
        query: String? = null,
        filters: Map<String, Any?> = emptyMap(),
        sort: String? = null,
        page: Int = 1,
        pageSize: Int = 50
    ): List<CanonicalModel>

    suspend fun modelDetails(repoId: String, revision: String? = null): CanonicalModel?

    /** Exact repository file list for a revision (immutable commit/tag/digest when resolvable). */
    suspend fun repositoryFiles(repoId: String, revision: String? = null): List<ArtifactVariant>

    /** Resolve a chosen artifact/variant to an immutable manifest entry. */
    suspend fun resolveArtifact(repoId: String, filePath: String, revision: String? = null): ArtifactVariant?

    suspend fun refresh()
    suspend fun enable()
    suspend fun disable()
    suspend fun auth(credentials: SourceCredentials)

    /** The artifact's download URL at download time (spec §5.2: never permanently cached); null when the
     * source does not resolve URLs (its limitation is in the connector's lastError). */
    fun downloadUrl(repoId: String, filePath: String, revision: String?): String? = null
}

data class SourceCredentials(
    val token: String? = null,
    val login: String? = null,
    /** Owning service domain (e.g. "modelscope.cn", "modelscope.ai"); required for
     * ModelScope so tokens are never mixed across domains (spec §4.2, §10.2). */
    val domain: String? = null
)

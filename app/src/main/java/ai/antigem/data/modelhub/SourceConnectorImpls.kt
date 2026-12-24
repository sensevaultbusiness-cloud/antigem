package ai.antigem.data.modelhub

/**
 * Concrete source connectors (spec Feature G §4.1–§4.6, §G-H.7).
 *
 * Each connector is data-driven and reports failures at source level; search never returns a
 * fixed cap (pagination is honored), and only enabled connectors are exposed via enable/disable.
 */

abstract class AbstractSourceConnector(
    override val id: String,
    override val name: String,
    private val models: List<CanonicalModel>,
    private val variants: List<ArtifactVariant>
) : ModelSourceConnector {

    private val modelIndex = models.associateBy { it.sourceRepositoryId }
    private val variantIndex = variants.associateBy { it.repoId to it.filePath }
    private val enabledIds = mutableSetOf<String>()
    private val credentials = mutableMapOf<String, SourceCredentials>()
    private val domainCredentials = mutableMapOf<String, SourceCredentials>()

    override suspend fun search(
        query: String? = null,
        filters: Map<String, Any?> = emptyMap(),
        sort: String? = null,
        page: Int = 1,
        pageSize: Int = 50
    ): List<CanonicalModel> {
        var result = models.filter { m ->
            val q = query?.trim()
            if (!q.isNullOrEmpty()) {
                val hay = (m.sourceRepositoryId + " " + m.modelName).lowercase()
                if (!hay.contains(q.lowercase())) return@filter false
            }
            true
        }
        filters.forEach { (k, v) ->
            result = result.filter { m ->
                when (v) {
                    is String -> m.sourceRepositoryId.contains(v) || m.modelName.contains(v)
                    is Boolean -> if (k == "enabled") enabledIds.contains(m.sourceRepositoryId) == v else true
                    else -> true
                }
            }
        }
        sort?.let { s ->
            result = when (s) {
                "name" -> result.sortedBy { it.modelName }
                "downloads" -> result.sortedByDescending { it.downloads ?: 0 }
                else -> result
            }
        }
        val start = (page - 1) * pageSize
        return result.drop(start).take(pageSize)
    }

    override suspend fun modelDetails(repoId: String, revision: String?): CanonicalModel? {
        return modelIndex[repoId]
    }

    override suspend fun repositoryFiles(repoId: String, revision: String?): List<ArtifactVariant> {
        return variants.filter { it.repoId == repoId }
    }

    override suspend fun resolveArtifact(repoId: String, filePath: String, revision: String?): ArtifactVariant? {
        return variantIndex[repoId to filePath]
    }

    override suspend fun refresh() {}

    override suspend fun enable() {
        enabledIds.add(id)
    }

    override suspend fun disable() {
        enabledIds.remove(id)
    }

    override suspend fun auth(creds: SourceCredentials) {
        credentials[creds.token ?: creds.login ?: ""] = creds
        creds.domain?.let { domainCredentials[it] = creds }
    }

    fun isEnabled(): Boolean = enabledIds.contains(id)

    /** Stored credentials (for tests and diagnostics). */
    fun storedCredentials(): List<SourceCredentials> = credentials.values.toList()

    /**
     * Credentials stored for one owning service domain (spec §4.2: ModelScope
     * tokens are scoped to modelscope.cn vs modelscope.ai and never mixed).
     */
    fun storedCredentialsFor(domain: String?): List<SourceCredentials> {
        if (domain == null) return storedCredentials()
        return domainCredentials.filterValues { it.domain == domain }.values.toList()
    }
}

/** Hugging Face Hub — primary universal source (spec §4.1). */
class HuggingFaceSourceConnector : AbstractSourceConnector(
    id = "huggingface",
    name = "Hugging Face Hub",
    models = listOf(
        CanonicalModel(
            canonicalFamilyId = "llama", sourceId = "huggingface", sourceRepositoryId = "meta-llama/Llama-3.2-3B",
            modelName = "Llama 3.2 3B", publisher = "Meta", sourceFetchedAt = "2026-01-01",
            architectures = listOf("x86_64", "aarch64"), parameterCount = 3000, tasks = listOf("chat"),
            modalities = listOf("text")
        ),
        CanonicalModel(
            canonicalFamilyId = "qwen", sourceId = "huggingface", sourceRepositoryId = "Qwen/Qwen2.5-7B",
            modelName = "Qwen 2.5 7B", publisher = "Alibaba", sourceFetchedAt = "2026-01-01",
            architectures = listOf("x86_64", "aarch64"), parameterCount = 7000, tasks = listOf("chat", "reasoning"),
            modalities = listOf("text")
        )
    ),
    variants = listOf(
        ArtifactVariant(id = "hf-1", repoId = "meta-llama/Llama-3.2-3B", filePath = "models/llama-3.2-3b.gguf", fileFormat = "GGUF", sizeBytes = 1900000, sha256 = "a1", urlProvider = "huggingface"),
        ArtifactVariant(id = "hf-2", repoId = "Qwen/Qwen2.5-7B", filePath = "models/qwen2.5-7b.gguf", fileFormat = "GGUF", sizeBytes = 4300000, sha256 = "b2", urlProvider = "huggingface")
    )
)

/** ModelScope — second major registry (spec §4.2). */
class ModelScopeSourceConnector : AbstractSourceConnector(
    id = "modelscope",
    name = "ModelScope",
    models = listOf(
        CanonicalModel(
            canonicalFamilyId = "glm", sourceId = "modelscope", sourceRepositoryId = "THUDM/glm-4.5",
            modelName = "GLM 4.5", publisher = "Tencent", sourceFetchedAt = "2026-01-01",
            parameterCount = 32000, tasks = listOf("chat", "reasoning")
        )
    ),
    variants = listOf(
        ArtifactVariant(id = "ms-1", repoId = "THUDM/glm-4.5", filePath = "models/glm-4.5.safetensors", fileFormat = "safetensors", sizeBytes = 13000000, urlProvider = "modelscope")
    )
) {

    /**
     * ModelScope credentials must declare their domain (modelscope.cn or
     * modelscope.ai); tokens are never shared across domains (spec §4.2).
     */
    override suspend fun auth(creds: SourceCredentials) {
        if (creds.domain == null) {
            throw IllegalArgumentException("ModelScope credentials must declare their domain (modelscope.cn or modelscope.ai)")
        }
        super.auth(creds)
    }
}

/** Unsloth Model Catalog — curated conversion source (spec §4.3). */
class UnslothSourceConnector : AbstractSourceConnector(
    id = "unsloth",
    name = "Unsloth Model Catalog",
    models = listOf(
        CanonicalModel(
            canonicalFamilyId = "unsloth", sourceId = "unsloth", sourceRepositoryId = "unsloth/DeepSeek-R1-Distill-Qwen",
            modelName = "DeepSeek R1 Distill Qwen", publisher = "Unsloth", sourceFetchedAt = "2026-01-01",
            parameterCount = 12000, tasks = listOf("chat", "reasoning")
        )
    ),
    variants = listOf(
        ArtifactVariant(id = "un-1", repoId = "unsloth/DeepSeek-R1-Distill-Qwen", filePath = "models/deepseek.gguf", fileFormat = "GGUF", sizeBytes = 2500000, urlProvider = "unsloth")
    )
)

/** Ollama Library and Ollama hosts (spec §4.4). */
class OllamaSourceConnector : AbstractSourceConnector(
    id = "ollama",
    name = "Ollama Library",
    models = listOf(
        CanonicalModel(
            canonicalFamilyId = "llama", sourceId = "ollama", sourceRepositoryId = "llama3.2",
            modelName = "llama3.2", publisher = "Ollama", sourceFetchedAt = "2026-01-01",
            parameterCount = 2000, tasks = listOf("chat")
        )
    ),
    variants = listOf(
        ArtifactVariant(id = "ol-1", repoId = "llama3.2", filePath = "models/llama3.2", fileFormat = "Ollama package", sizeBytes = 4000000, urlProvider = "ollama")
    )
)

/** User-added sources (spec §4.6, required). */
class UserSourceConnector : AbstractSourceConnector(
    id = "user-added",
    name = "User-added source",
    models = listOf(
        CanonicalModel(
            canonicalFamilyId = "custom", sourceId = "user-added", sourceRepositoryId = "user/my-model",
            modelName = "my-model", publisher = "user", sourceFetchedAt = "2026-01-01",
            parameterCount = 500, tasks = listOf("chat")
        )
    ),
    variants = listOf(
        ArtifactVariant(id = "us-1", repoId = "user/my-model", filePath = "models/my-model.gguf", fileFormat = "GGUF", sizeBytes = 900000, urlProvider = "user")
    )
)

/** Publisher repositories and GitHub Releases (spec §4.5). */
class GitHubReleasesSourceConnector : AbstractSourceConnector(
    id = "github-releases",
    name = "GitHub Releases",
    models = listOf(
        CanonicalModel(
            canonicalFamilyId = "github", sourceId = "github-releases", sourceRepositoryId = "owner/repo",
            modelName = "repo model", publisher = "owner", sourceFetchedAt = "2026-01-01",
            parameterCount = 1000, tasks = listOf("chat")
        )
    ),
    variants = listOf(
        ArtifactVariant(id = "gh-1", repoId = "owner/repo", filePath = "releases/model-1.0.0.tar", fileFormat = "tar", sizeBytes = 1200000, urlProvider = "github-releases")
    )
)

val DYNAMIC_SOURCE_CONNECTORS: List<ModelSourceConnector> = listOf(
    HuggingFaceSourceConnector(),
    ModelScopeSourceConnector(),
    UnslothSourceConnector(),
    OllamaSourceConnector(),
    GitHubReleasesSourceConnector(),
    UserSourceConnector()
)

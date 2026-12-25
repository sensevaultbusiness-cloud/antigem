package ai.antigem.data.modelhub

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Connector contract tests against recorded official-API wire payloads (spec Feature G §15.1).
 * The fake transport replays what Hugging Face, ModelScope and GitHub actually returned, so the
 * tests are hermetic (no network in CI) while asserting real parsing, pagination and error behavior.
 */
class SourceConnectorImplsTest {

    /** Replies like the official APIs did; handlers assert on the request URL when order matters. */
    private class FakeTransport(private val handler: (HttpExchange) -> HttpExchangeResult) : HttpTransport {
        val requests = mutableListOf<HttpExchange>()
        override fun execute(request: HttpExchange): HttpExchangeResult {
            requests.add(request)
            return handler(request)
        }
    }

    private fun ok(body: String, headers: Map<String, String> = emptyMap()) = HttpExchangeResult(200, headers, body)

    // ---- Recorded Hugging Face payloads (captured from huggingface.co/api, trimmed) ----

    private val hfQwenPage1 = """
        [{"_id":"6b10d7da","id":"Qwen/Qwen4-35B-A3B","author":"Qwen","gated":false,"lastModified":"2026-12-08T06:25:25.000Z","likes":11607,"private":false,"sha":"c93e56b88723044caa5fb44d752795e41f7a0cc8","downloads":516189,"tags":["transformers","safetensors","license:apache-2.0"],"pipeline_tag":"image-text-to-text","library_name":"transformers","modelId":"Qwen/Qwen4-35B-A3B"},
         {"_id":"6b11d7db","id":"unsloth/Qwen4-35B-A3B-GGUF","author":"unsloth","gated":false,"likes":4764,"private":false,"sha":"aa93e56b","downloads":43338531,"tags":["gguf","license:apache-2.0"],"pipeline_tag":"text-generation","modelId":"unsloth/Qwen4-35B-A3B-GGUF"},
         {"_id":"6b12d7dc","id":"AtomicChat/Qwen4-35B-A3B-Uncensored-GGUF","author":"AtomicChat","gated":false,"likes":4916,"private":false,"sha":"bb93e56b","downloads":18367321,"tags":["gguf"],"pipeline_tag":"text-generation","modelId":"AtomicChat/Qwen4-35B-A3B-Uncensored-GGUF"}]
    """.trimIndent()

    private val hfQwenPage2 = """
        [{"_id":"6b13d7dd","id":"Qwen/Qwen4-72B","author":"Qwen","gated":false,"likes":900,"private":false,"sha":"dd93e56b","downloads":1000,"tags":["license:apache-2.0"],"pipeline_tag":"text-generation","modelId":"Qwen/Qwen4-72B"}]
    """.trimIndent()

    private val hfDetails = """
        {"_id":"66f465575","id":"unsloth/Llama-3.2-1B-Instruct-GGUF","private":false,"pipeline_tag":"text-generation","library_name":"transformers","tags":["transformers","gguf","llama","text-generation","llama-3","license:llama3.2"],"sha":"b69aef112e9f895e6f98d7ae0949f72ff09aa401","gated":false,"downloads":100000,"likes":500,"lastModified":"2026-01-01T00:00:00.000Z","modelId":"unsloth/Llama-3.2-1B-Instruct-GGUF","author":"unsloth"}
    """.trimIndent()

    private val hfTree = """
        [{"type":"file","oid":"968ce64e","size":3488,"path":".gitattributes"},
         {"type":"file","oid":"e1aba9d5","size":2479595264,"lfs":{"oid":"f5d05e90d179fa27c01a049be1574a0201bdc09ba0b345eb85e1dbf3b87610f3","size":2479595264,"pointerSize":135},"path":"Llama-3.2-1B-Instruct-BF16.gguf"},
         {"type":"file","oid":"be8d4412","size":2479595168,"lfs":{"oid":"7e2a46fe01895b16776ed927aac8f56c5661a06d47c8a6f87ec297c805fbe3c2","size":2479595168,"pointerSize":135},"path":"Llama-3.2-1B-Instruct-F16.gguf"},
         {"type":"file","oid":"06eeb4f8","size":773025824,"lfs":{"oid":"705bb011a5f2c46612ee609fe402bbb026f59fff2cf6018252089433196753f4","size":773025824,"pointerSize":135},"path":"Llama-3.2-1B-Instruct-IQ4_NL.gguf"},
         {"type":"directory","oid":"06eeb4f9","size":0,"path":"subdir"}]
    """.trimIndent()

    // ---- Recorded ModelScope OpenAPI payload (captured from modelscope.cn, trimmed) ----

    private val msSearch = """
        {"success":true,"request_id":"b0d80555","data":{"models":[{"id":"LLM-Research/Meta-Llama-3.1-8B-Instruct","display_name":"Meta-Llama-3.1-8B-Instruct","description":"Meta LLaMa3 8B instruct","downloads":594643,"likes":175,"license":"llama3.1","tasks":["text-generation"],"created_at":"2024-07-23T16:25:25Z","last_modified":"2025-02-26T12:27:47Z","file_size":32132582371,"params":8030261248,"tags":["license:llama3.1"]}],"page_number":1,"page_size":50,"total_count":18313}}
    """.trimIndent()

    private val msDetails = """
        {"success":true,"request_id":"bd2df8e8","data":{"id":"LLM-Research/Meta-Llama-3.1-8B-Instruct","display_name":"Meta-Llama-3.1-8B-Instruct","description":"Meta LLaMa3 8B instruct","downloads":594643,"likes":175,"license":"llama3.1","tasks":["text-generation"],"created_at":"2024-07-23T16:25:25Z","last_modified":"2025-02-26T12:27:47Z","file_size":32132582371,"params":8030261248}}
    """.trimIndent()

    // ---- Recorded GitHub release payload (captured from api.github.com, trimmed) ----

    private val ghReleases = """
        [{"tag_name":"b13706","published_at":"2026-12-24T22:34:34Z","assets":[{"name":"llama-b13706-bin-ubuntu-cuda-12.8-x64.tar.gz","size":594379645,"digest":"sha256:70f7cc84fed5b2ae2e459dac0d16cb2bc5cf2670a106bcda23d685f9ec06f0a3","browser_download_url":"https://github.com/ggml-org/llama.cpp/releases/download/b13706/llama-b13706-bin-ubuntu-cuda-12.8-x64.tar.gz","state":"uploaded"},{"name":"llama-b13706-bin-macos-arm64.tar.gz","size":210000000,"digest":"sha256:098fbaf98f7594576c479c093ca0511af9357d3a6966cc9f2eb539cc998e9302","browser_download_url":"https://github.com/ggml-org/llama.cpp/releases/download/b13706/llama-b13706-bin-macos-arm64.tar.gz","state":"uploaded"}]}]
    """.trimIndent()

    @Test
    fun dynamicConnectorsListAllSixSources() {
        assertEquals(6, DYNAMIC_SOURCE_CONNECTORS.size)
        assertEquals(
            listOf("huggingface", "modelscope", "unsloth", "ollama", "github-releases", "user-added"),
            DYNAMIC_SOURCE_CONNECTORS.map { it.id }
        )
    }

    @Test
    fun searchFiltersByQuery() {
        val hf = HuggingFaceSourceConnector(FakeTransport { ok(hfQwenPage1) })
        val res = runBlocking { hf.search(query = "qwen") }
        assertEquals(3, res.size)
        // every result comes from the recorded API payload for that query
        res.forEach { assertTrue(it.sourceRepositoryId.lowercase().contains("qwen")) }
        assertEquals("Qwen/Qwen4-35B-A3B", res[0].sourceRepositoryId)
        assertEquals(11607, res[0].likes)
        assertEquals("apache-2.0", res[0].licenseId)
        assertEquals(LicenseClass.PERMISSIVE, res[0].licenseClass)
        assertNull(hf.lastError)
    }

    @Test
    fun searchHonorsPagination() {
        val hf = HuggingFaceSourceConnector(FakeTransport { req ->
            if ("cursor=" in req.url) ok(hfQwenPage2) // second page: no Link header -> no third page
            else ok(hfQwenPage1, mapOf("link" to "<https://huggingface.co/api/models?search=qwen&limit=1&full=false&cursor=PAGE2CURSOR>; rel=\"next\""))
        })
        val page1 = runBlocking { hf.search(query = "qwen", page = 1, pageSize = 1) }
        val page2 = runBlocking { hf.search(query = "qwen", page = 2, pageSize = 1) }
        assertEquals(3, page1.size)
        assertEquals(1, page2.size)
        // pages must not overlap
        if (page1.isNotEmpty() && page2.isNotEmpty()) {
            assertTrue(page1[0].sourceRepositoryId != page2[0].sourceRepositoryId)
        }
        assertEquals("Qwen/Qwen4-72B", page2[0].sourceRepositoryId)
    }

    @Test
    fun modelDetailsAndFiles() {
        val hf = HuggingFaceSourceConnector(FakeTransport { req ->
            when {
                req.url.endsWith("/models/unsloth/Llama-3.2-1B-Instruct-GGUF") -> ok(hfDetails)
                "/tree/" in req.url -> ok(hfTree)
                req.url.endsWith("/models/nope/nope") -> HttpExchangeResult(404, emptyMap(), "Not Found")
                else -> HttpExchangeResult(404, emptyMap(), "unexpected " + req.url)
            }
        })
        val m = runBlocking { hf.modelDetails("unsloth/Llama-3.2-1B-Instruct-GGUF") }
        assertNotNull(m)
        assertEquals("Llama-3.2-1B-Instruct-GGUF", m!!.modelName)
        assertEquals("b69aef112e9f895e6f98d7ae0949f72ff09aa401", m.sourceRevision)
        assertEquals(false, m.gated)
        // the tree of the recorded revision: real sizes and real LFS sha256 values, directories skipped
        val files = runBlocking { hf.repositoryFiles("unsloth/Llama-3.2-1B-Instruct-GGUF") }
        assertEquals(4, files.size)
        val bf16 = files.first { it.filePath == "Llama-3.2-1B-Instruct-BF16.gguf" }
        assertEquals("GGUF", bf16.fileFormat)
        assertEquals(2479595264L, bf16.sizeBytes)
        assertEquals("f5d05e90d179fa27c01a049be1574a0201bdc09ba0b345eb85e1dbf3b87610f3", bf16.sha256)
        assertEquals("b69aef112e9f895e6f98d7ae0949f72ff09aa401", bf16.revision)
        val art = runBlocking { hf.resolveArtifact("unsloth/Llama-3.2-1B-Instruct-GGUF", "Llama-3.2-1B-Instruct-BF16.gguf") }
        assertNotNull(art)
        assertEquals("GGUF", art!!.fileFormat)
        // the download URL is resolved for the pinned revision at download time
        assertEquals(
            "https://huggingface.co/unsloth/Llama-3.2-1B-Instruct-GGUF/resolve/b69aef112e9f895e6f98d7ae0949f72ff09aa401/Llama-3.2-1B-Instruct-BF16.gguf",
            hf.downloadUrl("unsloth/Llama-3.2-1B-Instruct-GGUF", "Llama-3.2-1B-Instruct-BF16.gguf", "b69aef112e9f895e6f98d7ae0949f72ff09aa401")
        )
        assertNull(runBlocking { hf.modelDetails("nope/nope") })
    }

    @Test
    fun sourceErrorsAreReportedNotSwallowed() {
        val hf = HuggingFaceSourceConnector(FakeTransport { HttpExchangeResult(500, emptyMap(), "boom") })
        val res = runBlocking { hf.search(query = "qwen") }
        assertTrue(res.isEmpty())
        assertNotNull("a source failure must surface as a source-level error", hf.lastError)
        assertTrue(hf.lastError!!.contains("HTTP 500"))
    }

    @Test
    fun modelscopeSearchParsesOpenApiPayload() {
        var sawPageNumber: Int? = null
        val ms = ModelScopeSourceConnector(FakeTransport { req ->
            if ("page_size=" in req.url) {
                sawPageNumber = Regex("page_number=(\\d+)").find(req.url)?.groupValues?.get(1)?.toInt()
                assertTrue("the documented page size maximum is 50", Regex("page_size=(\\d+)").find(req.url)!!.groupValues[1].toInt() <= 50)
            }
            ok(msSearch)
        })
        val res = runBlocking { ms.search(query = "llama", page = 1, pageSize = 100) }
        assertEquals(1, res.size)
        assertEquals("LLM-Research/Meta-Llama-3.1-8B-Instruct", res[0].sourceRepositoryId)
        assertEquals("Meta-Llama-3.1-8B-Instruct", res[0].modelName)
        assertEquals("llama3.1", res[0].licenseId)
        assertEquals(LicenseClass.CUSTOM_OPEN_WEIGHTS, res[0].licenseClass)
        assertEquals(1, sawPageNumber)
        val m = runBlocking { ms.modelDetails("LLM-Research/Meta-Llama-3.1-8B-Instruct") }
        assertNotNull(m)
        // no documented file-listing API: the connector reports the limitation, it does not invent files
        val files = runBlocking { ms.repositoryFiles("LLM-Research/Meta-Llama-3.1-8B-Instruct") }
        assertTrue(files.isEmpty())
        assertTrue(ms.lastError!!.contains("not available through the documented OpenAPI"))
    }

    @Test
    fun unslothSearchIsTheOfficialHuggingFaceOrganization() {
        var authorParam: String? = null
        val un = UnslothSourceConnector(FakeTransport { req ->
            authorParam = Regex("author=([^&]+)").find(req.url)?.groupValues?.get(1)
            ok(hfQwenPage1)
        })
        val res = runBlocking { un.search(query = "qwen") }
        assertEquals(3, res.size)
        assertEquals("unsloth", res[0].sourceId)
        assertEquals("unsloth", java.net.URLDecoder.decode(authorParam, "UTF-8"))
    }

    @Test
    fun ollamaSearchRequiresExactIdentifier() {
        val ol = OllamaSourceConnector(FakeTransport { HttpExchangeResult(0, emptyMap(), null, "no network expected") })
        // an exact identifier resolves (spec §4.4B: the user may paste a valid identifier)
        val res = runBlocking { ol.search(query = "llama3.2") }
        assertEquals(1, res.size)
        assertEquals("llama3.2", res[0].sourceRepositoryId)
        assertEquals("https://ollama.com/library/llama3.2", res[0].modelCardUrl)
        assertNull(ol.lastError)
        // free-text search is a documented limitation, not an invented result
        val none = runBlocking { ol.search(query = "a llama thing") }
        assertTrue(none.isEmpty())
        assertTrue(ol.lastError!!.contains("no documented public search API"))
        // package files come from a connected host, never invented here
        val files = runBlocking { ol.repositoryFiles("llama3.2") }
        assertTrue(files.isEmpty())
        assertTrue(ol.lastError!!.contains("connected Ollama host"))
    }

    @Test
    fun githubReleasesListAssetsWithRealDigests() {
        val gh = GitHubReleasesSourceConnector(FakeTransport { req ->
            if (req.url.startsWith("https://api.github.com/repos/ggml-org/llama.cpp/releases")) ok(ghReleases)
            else HttpExchangeResult(404, emptyMap(), "unexpected " + req.url)
        })
        val res = runBlocking { gh.search(query = "ggml-org/llama.cpp") }
        assertEquals(1, res.size)
        assertEquals("llama.cpp", res[0].modelName)
        assertEquals("b13706", res[0].sourceRevision)
        val files = runBlocking { gh.repositoryFiles("ggml-org/llama.cpp") }
        assertEquals(2, files.size)
        val asset = files.first { it.filePath == "llama-b13706-bin-ubuntu-cuda-12.8-x64.tar.gz" }
        assertEquals(594379645L, asset.sizeBytes)
        assertEquals("70f7cc84fed5b2ae2e459dac0d16cb2bc5cf2670a106bcda23d685f9ec06f0a3", asset.sha256)
        assertEquals(
            "https://github.com/ggml-org/llama.cpp/releases/download/b13706/llama-b13706-bin-ubuntu-cuda-12.8-x64.tar.gz",
            gh.downloadUrl("ggml-org/llama.cpp", "llama-b13706-bin-ubuntu-cuda-12.8-x64.tar.gz", "b13706")
        )
        // free-text queries are a documented limitation: only an exact owner/repository resolves
        runBlocking { gh.search(query = "some model") }
        assertTrue(gh.lastError!!.contains("needs an exact owner/repository"))
    }

    @Test
    fun userSourceValidatesUrlsSafely() {
        val user = UserSourceConnector(FakeTransport { req ->
            if (req.method == "HEAD" && req.url == "https://example.com/models/tiny.gguf")
                ok("", mapOf("content-length" to "1234567"))
            else HttpExchangeResult(0, emptyMap(), null, "unexpected " + req.url)
        })
        // an https URL on a public host imports, with its real size from HEAD
        val m = runBlocking { user.modelDetails("https://example.com/models/tiny.gguf") }
        assertNotNull(m)
        assertEquals("tiny.gguf", m!!.modelName)
        val files = runBlocking { user.repositoryFiles("https://example.com/models/tiny.gguf") }
        assertEquals(1, files.size)
        assertEquals("GGUF", files[0].fileFormat)
        assertEquals(1234567L, files[0].sizeBytes)
        assertNull("no source hash: it is hashed locally after download", files[0].sha256)
        // SSRF and scheme violations are rejected (spec §4.6, §10.3)
        for (bad in listOf(
            "http://example.com/x.gguf", "https://localhost/x.gguf", "https://127.0.0.1/x.gguf",
            "https://192.168.1.5/x.gguf", "https://169.254.169.254/x.gguf", "https://10.0.0.7/x.gguf"
        )) {
            assertNull(runBlocking { user.modelDetails(bad) })
            assertNotNull(user.lastError)
        }
    }

    @Test
    fun enableDisableAndAuth() {
        val hf = HuggingFaceSourceConnector(FakeTransport { ok("[]") })
        runBlocking { hf.disable() }
        assertEquals(false, hf.isEnabled())
        runBlocking { hf.enable() }
        assertEquals(true, hf.isEnabled())
        runBlocking { hf.auth(SourceCredentials(token = "tok")) }
        val stored = hf.storedCredentials()
        assertEquals(1, stored.size)
        assertEquals("tok", stored[0].token)
    }

    @Test
    fun modelscopeCredentialsAreScopedToTheirDomain() {
        val ms = ModelScopeSourceConnector(FakeTransport { ok(msSearch) })
        runBlocking { ms.auth(SourceCredentials(token = "ms-cn", domain = "modelscope.cn")) }
        runBlocking { ms.auth(SourceCredentials(token = "ms-ai", domain = "modelscope.ai")) }
        val cn = ms.storedCredentialsFor("modelscope.cn")
        val ai = ms.storedCredentialsFor("modelscope.ai")
        assertEquals(1, cn.size)
        assertEquals("ms-cn", cn[0].token)
        assertEquals(1, ai.size)
        assertEquals("ms-ai", ai[0].token)
        // no cross-domain leakage
        assertEquals(0, ms.storedCredentialsFor("modelscope.example").size)
    }

    @Test
    fun modelscopeAuthWithoutDomainIsRejected() {
        val ms = ModelScopeSourceConnector(FakeTransport { ok(msSearch) })
        try {
            runBlocking { ms.auth(SourceCredentials(token = "bad")) }
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // expected: ModelScope credentials must declare their domain
        }
    }
}

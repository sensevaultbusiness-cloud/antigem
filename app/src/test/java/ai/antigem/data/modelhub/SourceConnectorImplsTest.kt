package ai.antigem.data.modelhub

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SourceConnectorImplsTest {

    @Test
    fun dynamicConnectorsListAllSixSources() {
        assertEquals(6, DYNAMIC_SOURCE_CONNECTORS.size)
    }

    @Test
    fun searchFiltersByQuery() {
        val hf = HuggingFaceSourceConnector()
        val res = runBlocking { hf.search(query = "qwen") }
        assertEquals(1, res.size)
        assertEquals("Qwen 2.5 7B", res[0].modelName)
    }

    @Test
    fun searchHonorsPagination() {
        val hf = HuggingFaceSourceConnector()
        val page1 = runBlocking { hf.search(page = 1, pageSize = 1) }
        val page2 = runBlocking { hf.search(page = 2, pageSize = 1) }
        assertEquals(1, page1.size)
        assertEquals(1, page2.size)
        // pages must not overlap
        if (page1.isNotEmpty() && page2.isNotEmpty()) {
            assertTrue(page1[0].modelName != page2[0].modelName)
        }
    }

    @Test
    fun modelDetailsAndFiles() {
        val hf = HuggingFaceSourceConnector()
        val m = runBlocking { hf.modelDetails("meta-llama/Llama-3.2-3B") }
        assertNotNull(m)
        assertEquals("Llama 3.2 3B", m!!.modelName)
        val files = runBlocking { hf.repositoryFiles("meta-llama/Llama-3.2-3B") }
        assertEquals(1, files.size)
        val art = runBlocking { hf.resolveArtifact("meta-llama/Llama-3.2-3B", "models/llama-3.2-3b.gguf") }
        assertNotNull(art)
        assertEquals("GGUF", art!!.fileFormat)
        assertNull(runBlocking { hf.modelDetails("nope/nope") })
    }

    @Test
    fun enableDisableAndAuth() {
        val hf = HuggingFaceSourceConnector()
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
        val ms = ModelScopeSourceConnector()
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
        val ms = ModelScopeSourceConnector()
        try {
            runBlocking { ms.auth(SourceCredentials(token = "bad")) }
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // expected: ModelScope credentials must declare their domain
        }
    }
}

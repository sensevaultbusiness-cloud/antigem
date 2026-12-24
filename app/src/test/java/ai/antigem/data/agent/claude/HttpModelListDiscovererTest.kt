package ai.antigem.data.agent.claude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpModelListDiscovererTest {

    @Test
    fun parseModelListResponseExtractsIds() {
        val raw = """[{"id":"m1","name":"Model One"},{"id":"m2","name":"Model Two"}]"""
        val models = parseModelListResponse(raw)
        assertEquals(2, models.size)
        assertEquals("m1", models[0].modelId)
        assertEquals("m2", models[1].modelId)
        assertTrue(models.all { it.available })
    }

    @Test
    fun parseModelListResponseEmptyWhenNoIds() {
        assertEquals(0, parseModelListResponse("not json").size)
        assertEquals(0, parseModelListResponse("""{"data":[]}""").size)
    }
}

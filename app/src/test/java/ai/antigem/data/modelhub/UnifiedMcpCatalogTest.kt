package ai.antigem.data.modelhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedMcpCatalogTest {

    @Test
    fun allNineRequiredEntriesExistWithMetadata() {
        for (id in requiredMcpEntryIds) {
            val e = UNIFIED_MCP_CATALOG.firstOrNull { it.id == id }
            assertNotNull("missing entry $id", e)
            val entry = e!!
            assertTrue("entry $id needs a name", entry.name.isNotBlank())
            assertTrue("entry $id needs a publisher", entry.publisher.isNotBlank())
            assertTrue("entry $id needs an official source URL", entry.officialSourceUrl.startsWith("http"))
            assertTrue("entry $id needs a purpose", entry.purpose.isNotBlank())
            assertTrue("entry $id needs at least one transport", !entry.transports.isNullOrEmpty())
        }
    }

    @Test
    fun requiredEntryIdsAreExactlyNine() {
        assertEquals(9, requiredMcpEntryIds.size)
    }

    @Test
    fun catalogContainsExactlyTheRequiredEntries() {
        val ids = UNIFIED_MCP_CATALOG.map { it.id }.toSet()
        assertEquals(requiredMcpEntryIds, ids)
    }
}

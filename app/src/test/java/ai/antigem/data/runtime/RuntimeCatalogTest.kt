package ai.antigem.data.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch 2 audit: the selection and adapter lists are projections of
 * [RUNTIME_CATALOG] (single source of truth).
 */
class RuntimeCatalogTest {

    @Test
    fun selectionListCoversEveryCatalogEntry() {
        assertEquals(RUNTIME_CATALOG.map { it.id }.toSet(), RUNTIME_SELECTION.map { it.id }.toSet())
    }

    @Test
    fun adapterListCoversEveryCatalogEntry() {
        assertEquals(RUNTIME_CATALOG.map { it.id }.toSet(), ALL_RUNTIME_ADAPTERS.map { it.id }.toSet())
    }

    @Test
    fun derivedListsCarryTheCatalogFields() {
        for (entry in RUNTIME_CATALOG) {
            val option = RUNTIME_SELECTION.first { it.id == entry.id }
            val adapter = ALL_RUNTIME_ADAPTERS.first { it.id == entry.id }
            assertEquals(entry.selectionArtifactFormats, option.artifactFormats)
            assertEquals(entry.restrictions.joinToString("; "), option.restriction)
            assertEquals(entry.adapterArtifactFormats, adapter.artifactFormats)
            assertEquals(entry.restrictions, adapter.restrictions)
            assertEquals(entry.securityRequirements, adapter.securityRequirements)
            assertEquals(entry.verificationRequirements, adapter.verificationRequirements)
        }
    }

    @Test
    fun ollamaIsAGgufForSelectionButNotAnAdapterGguf() {
        val option = RUNTIME_SELECTION.first { it.id == "ollama" }
        val adapter = ALL_RUNTIME_ADAPTERS.first { it.id == "ollama" }
        assertTrue("GGUF" in option.artifactFormats)
        assertEquals(listOf("Ollama package"), adapter.artifactFormats)
    }
}

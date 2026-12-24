package ai.antigem.data.modelhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelHubSchemaTest {

    @Test
    fun schemaVersionIsOne() {
        assertEquals(1, MODEL_HUB_DB_VERSION)
    }

    @Test
    fun tableNamesAreTheNineRequiredTables() {
        assertEquals(
            listOf(
                "model_sources",
                "model_metadata_cache",
                "model_artifacts",
                "model_download_tasks",
                "model_installations",
                "runtime_installations",
                "model_hosts",
                "model_runtime_assignments",
                "model_capability_tests"
            ),
            modelHubTableNames()
        )
    }

    @Test
    fun everySchemaStatementCreatesItsTable() {
        assertEquals(modelHubTableNames().size, MODEL_HUB_SCHEMA_V1.size)
        MODEL_HUB_SCHEMA_V1.forEachIndexed { i, sql ->
            val table = modelHubTableNames()[i]
            assertTrue(sql.startsWith("CREATE TABLE IF NOT EXISTS $table"), "statement $i does not create $table: $sql")
        }
    }
}

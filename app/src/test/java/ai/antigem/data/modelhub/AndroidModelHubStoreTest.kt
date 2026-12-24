package ai.antigem.data.modelhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidModelHubStoreTest {

    @Test
    fun schemaCreatesAllNineTables() {
        assertEquals(9, MODEL_HUB_SCHEMA_V1.size)
        for (t in modelHubTableNames()) {
            assertTrue(
                "missing schema statement for table $t",
                MODEL_HUB_SCHEMA_V1.any { it.contains("CREATE TABLE IF NOT EXISTS $t") }
            )
        }
    }

    @Test
    fun dbVersionIsOne() {
        assertEquals(1, MODEL_HUB_DB_VERSION)
    }
}

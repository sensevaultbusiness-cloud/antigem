package ai.antigem.ui.homelayout

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/**
 * Installed tab screen (spec §11.1: installed models/variants per host).
 * Presentational: shows one row per installed model/variant.
 */
@Composable
fun LocalAiHubInstalledScreen(models: List<LocalAiHubInstalledModelUi>) {
    Column {
        if (models.isEmpty()) {
            Text(text = "No installed models")
        }
        models.forEach { m ->
            Column {
                Text(text = "${m.modelId} state=${m.state}")
            }
        }
    }
}

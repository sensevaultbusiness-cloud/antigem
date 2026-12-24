package ai.antigem.ui.homelayout

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/**
 * Discover tab screen (spec §11.1: federated model search across enabled
 * sources). Presentational: shows one row per discovered model/variant.
 */
@Composable
fun LocalAiHubDiscoverScreen(models: List<LocalAiHubDiscoverModelUi>) {
    Column {
        if (models.isEmpty()) {
            Text(text = "No models")
        }
        models.forEach { m ->
            Column {
                Text(text = "${m.modelId} ${m.name} publisher=${m.publisher} license=${m.licenseClass} gated=${m.gated}")
            }
        }
    }
}

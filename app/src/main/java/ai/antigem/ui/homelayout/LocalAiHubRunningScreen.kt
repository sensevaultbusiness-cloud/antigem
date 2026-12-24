package ai.antigem.ui.homelayout

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/**
 * Running tab screen (spec §11.1: models currently loaded, with runtime
 * status). Presentational: shows one row per running model.
 */
@Composable
fun LocalAiHubRunningScreen(models: List<LocalAiHubRunningModelUi>) {
    Column {
        if (models.isEmpty()) {
            Text(text = "No running models")
        }
        models.forEach { m ->
            Column {
                Text(text = "${m.modelId} runtime=${m.runtimeId} status=${m.status}")
            }
        }
    }
}

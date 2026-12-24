package ai.antigem.ui.homelayout

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun LocalAiHubSourcesScreen(
    sources: List<LocalAiHubSourceUi>,
    onEnable: (String) -> Unit,
    onDisable: (String) -> Unit
) {
    Column {
        if (sources.isEmpty()) {
            Text(text = "No sources")
        }
        sources.forEach { s ->
            Column {
                Text(text = "${s.name} enabled=${s.enabled}")
                if (s.enabled) {
                    Button(onClick = { onDisable(s.id) }) { Text("Disable") }
                } else {
                    Button(onClick = { onEnable(s.id) }) { Text("Enable") }
                }
            }
        }
    }
}

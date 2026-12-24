package ai.antigem.ui.homelayout

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun LocalAiHubLiteRtScreen(
    models: List<LocalAiHubLiteRtModelUi>,
    onRun: (String) -> Unit,
    onStop: (String) -> Unit
) {
    Column {
        if (models.isEmpty()) {
            Text(text = "No LiteRT models")
        }
        models.forEach { m ->
            Column {
                Text(text = "${m.name} version=${m.version} running=${m.running}")
                if (m.running) {
                    Button(onClick = { onStop(m.id) }) { Text("Stop") }
                } else {
                    Button(onClick = { onRun(m.id) }) { Text("Run") }
                }
            }
        }
    }
}

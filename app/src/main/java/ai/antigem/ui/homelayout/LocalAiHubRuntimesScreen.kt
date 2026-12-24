package ai.antigem.ui.homelayout

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun LocalAiHubRuntimesScreen(
    runtimes: List<LocalAiHubRuntimeUi>,
    onInstall: (String) -> Unit,
    onUpdate: (String) -> Unit
) {
    Column {
        if (runtimes.isEmpty()) {
            Text(text = "No runtimes")
        }
        runtimes.forEach { r ->
            Column {
                Text(text = "${r.runtimeId} version=${r.version} status=${r.status}")
                Button(onClick = { onInstall(r.id) }) { Text("Install") }
                Button(onClick = { onUpdate(r.id) }) { Text("Update") }
            }
        }
    }
}

package ai.antigem.ui.homelayout

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun LocalAiHubHostsScreen(
    hosts: List<LocalAiHubHostUi>,
    onPair: (LocalAiHubHostUi) -> Unit,
    onRefresh: (String) -> Unit
) {
    Column {
        if (hosts.isEmpty()) {
            Text(text = "No hosts")
        }
        hosts.forEach { h ->
            Column {
                Text(text = "${h.label} (${h.kind}) paired=${h.paired}")
                Button(onClick = { onPair(h) }) { Text("Pair") }
                Button(onClick = { onRefresh(h.hostId) }) { Text("Refresh") }
            }
        }
    }
}

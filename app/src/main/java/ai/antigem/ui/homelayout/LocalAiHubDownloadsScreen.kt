package ai.antigem.ui.homelayout

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun LocalAiHubDownloadsScreen(
    tasks: List<LocalAiHubDownloadTaskUi>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onVerify: (String) -> Unit
) {
    Column {
        if (tasks.isEmpty()) {
            Text(text = "No downloads")
        }
        tasks.forEach { t ->
            Column {
                Text(text = "${t.modelId} ${t.filePath} status=${t.status} ${t.downloadedBytes}/${t.totalBytes}")
                when (t.status) {
                    "PAUSED" -> Button(onClick = { onResume(t.id) }) { Text("Resume") }
                    else -> Button(onClick = { onCancel(t.id) }) { Text("Cancel") }
                }
            }
        }
    }
}

package ai.antigem.ui.homelayout

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun LocalAiHubAddToClaudeCodeButton(
    modelId: String?,
    action: AddToClaudeCodeAction,
    onAdd: (String) -> Unit
) {
    when (action) {
        AddToClaudeCodeAction.ENABLED -> Button(onClick = { modelId?.let(onAdd) }) { Text("Add to Claude Code") }
        AddToClaudeCodeAction.CHAT_ONLY_OFFER -> Text(text = "Chat-only only; add as a Claude Code chat-only provider where supported")
        AddToClaudeCodeAction.DISABLED -> Text(text = "Add to Claude Code unavailable (CLAUDE_CODE_AGENT_VERIFIED not reached)")
    }
}

package ai.antigem.ui.homelayout

import ai.antigem.data.modelhub.ModelInstallState

/**
 * Pure UI state for the Local AI Hub screens (spec §11: Downloads, Runtimes,
 * Devices/Hosts, Sources, Existing On-device LiteRT).
 * This file intentionally has no Compose imports so it can be unit tested.
 */
data class LocalAiHubDownloadTaskUi(
    val id: String,
    val modelId: String,
    val filePath: String,
    val status: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val revision: String?
)

data class LocalAiHubRuntimeUi(
    val id: String,
    val runtimeId: String,
    val version: String?,
    val status: String,
    val installedAt: String?
)

data class LocalAiHubHostUi(
    val id: String,
    val hostId: String,
    val kind: String,
    val label: String,
    val paired: Boolean,
    val lastSeen: String?
)

data class LocalAiHubSourceUi(
    val id: String,
    val sourceId: String,
    val name: String,
    val enabled: Boolean,
    val lastRefresh: String?
)

data class LocalAiHubLiteRtModelUi(
    val id: String,
    val name: String,
    val version: String?,
    val running: Boolean
)

/** What the "Add to Claude Code" action should do for a model. */
enum class AddToClaudeCodeAction {
    ENABLED,
    DISABLED,
    CHAT_ONLY_OFFER
}

/**
 * Local AI Hub tab lookup: is this tab the one with the given id?
 */
fun LocalAiHubTab.isOnScreen(tabId: String): Boolean = id == tabId

/**
 * Gate for the "Add to Claude Code" action (spec §11.3): it must stay
 * disabled (or clearly offer a separate chat-only option) until the model's
 * Claude Code agent compatibility level is verified.
 */
fun claudeCodeAddAction(model: ModelInstallState?): AddToClaudeCodeAction {
    if (model == null) return AddToClaudeCodeAction.DISABLED
    return when (model) {
        ModelInstallState.INSTALLED,
        ModelInstallState.LOADED,
        ModelInstallState.INFERENCE_TEST_PASSED,
        ModelInstallState.TOOL_TEST_FAILED -> AddToClaudeCodeAction.CHAT_ONLY_OFFER
        else -> AddToClaudeCodeAction.DISABLED
    }
}

/** A model visible in the Discover tab (one row per discovered model/variant). */
data class LocalAiHubDiscoverModelUi(
    val id: String,
    val modelId: String,
    val name: String,
    val publisher: String,
    val licenseClass: String,
    val gated: Boolean
)

/** A model with an installation (Installed tab). */
data class LocalAiHubInstalledModelUi(
    val id: String,
    val modelId: String,
    val state: String
)

/** A model currently running on a runtime (Running tab). */
data class LocalAiHubRunningModelUi(
    val id: String,
    val modelId: String,
    val runtimeId: String?,
    val status: String
)

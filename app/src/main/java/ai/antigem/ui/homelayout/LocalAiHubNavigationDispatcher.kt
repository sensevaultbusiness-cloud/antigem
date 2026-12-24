package ai.antigem.ui.homelayout

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Single navigation dispatcher for all 8 Local AI Hub tabs (spec §11.1).
 *
 * Renders a [TabRow] bound to [LOCAL_AI_HUB_TABS] and delegates each tab id
 * to the corresponding screen composable. Screens receive empty lists by
 * default; callers wire real data through the lambda parameters.
 */
@Composable
fun LocalAiHubNavigationDispatcher(
    discoverModels: List<LocalAiHubDiscoverModelUi> = emptyList(),
    installedModels: List<LocalAiHubInstalledModelUi> = emptyList(),
    runningModels: List<LocalAiHubRunningModelUi> = emptyList(),
    downloadTasks: List<LocalAiHubDownloadTaskUi> = emptyList(),
    onPauseDownload: (String) -> Unit = {},
    onResumeDownload: (String) -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
    onVerifyDownload: (String) -> Unit = {},
    runtimes: List<LocalAiHubRuntimeUi> = emptyList(),
    onInstallRuntime: (String) -> Unit = {},
    onUpdateRuntime: (String) -> Unit = {},
    hosts: List<LocalAiHubHostUi> = emptyList(),
    onPairHost: (LocalAiHubHostUi) -> Unit = {},
    onRefreshHost: (String) -> Unit = {},
    sources: List<LocalAiHubSourceUi> = emptyList(),
    onEnableSource: (String) -> Unit = {},
    onDisableSource: (String) -> Unit = {},
    litertModels: List<LocalAiHubLiteRtModelUi> = emptyList(),
    onRunLiteRt: (String) -> Unit = {},
    onStopLiteRt: (String) -> Unit = {}
) {
    var selectedTabId by remember { mutableStateOf(LOCAL_AI_HUB_TABS.first().id) }
    val selectedTabIndex = LOCAL_AI_HUB_TABS.indexOfFirst { it.id == selectedTabId }.coerceAtLeast(0)

    Column {
        TabRow(selectedTabIndex = selectedTabIndex, containerColor = Color.Transparent) {
            LOCAL_AI_HUB_TABS.forEachIndexed { i, tab ->
                Tab(
                    selected = tab.id == selectedTabId,
                    onClick = { selectedTabId = tab.id },
                    text = { Text(tab.title) }
                )
            }
        }

        when (selectedTabId) {
            "discover" -> LocalAiHubDiscoverScreen(models = discoverModels)
            "installed" -> LocalAiHubInstalledScreen(models = installedModels)
            "running" -> LocalAiHubRunningScreen(models = runningModels)
            "downloads" -> LocalAiHubDownloadsScreen(
                tasks = downloadTasks,
                onPause = onPauseDownload,
                onResume = onResumeDownload,
                onCancel = onCancelDownload,
                onVerify = onVerifyDownload
            )
            "runtimes" -> LocalAiHubRuntimesScreen(
                runtimes = runtimes,
                onInstall = onInstallRuntime,
                onUpdate = onUpdateRuntime
            )
            "hosts" -> LocalAiHubHostsScreen(
                hosts = hosts,
                onPair = onPairHost,
                onRefresh = onRefreshHost
            )
            "sources" -> LocalAiHubSourcesScreen(
                sources = sources,
                onEnable = onEnableSource,
                onDisable = onDisableSource
            )
            "litert" -> LocalAiHubLiteRtScreen(
                models = litertModels,
                onRun = onRunLiteRt,
                onStop = onStopLiteRt
            )
        }
    }
}

/**
 * Expected screen composable base name for a tab id (e.g. "discover" ->
 * "LocalAiHubDiscoverScreen"). Used by tests to verify that every declared
 * tab id has a matching screen composable.
 */
fun LocalAiHubTab.screenComposableBaseName(): String = "LocalAiHub" + when (id) {
    "discover" -> "Discover"
    "installed" -> "Installed"
    "running" -> "Running"
    "downloads" -> "Downloads"
    "runtimes" -> "Runtimes"
    "hosts" -> "Hosts"
    "sources" -> "Sources"
    "litert" -> "LiteRt"
    else -> throw IllegalArgumentException("unknown tab id $id")
}

package ai.antigem.ui.homelayout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import ai.antigem.data.localllm.LocalLlmBridgeClient
import ai.antigem.data.localllm.LocalLlmEngine
import ai.antigem.data.modelhub.AndroidModelHubStore
import ai.antigem.ui.components.AppToastHelper
import ai.antigem.ui.components.ChatToastType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Production wiring of the Local AI Hub (spec §11): the eight tabs render the
 * real persisted modelhub state (AndroidModelHubStore) and their actions run
 * the real download / install path (DownloadManager + FileInstallEngine,
 * see [LocalAiHubController]). Mounted under Settings → On-device.
 */
@Composable
fun LocalAiHubPanel() {
    val context = LocalContext.current
    val store = remember { AndroidModelHubStore(context) }
    val controller = remember(store) { LocalAiHubController(store, File(context.filesDir, "modelhub_staging")) }
    val scope = rememberCoroutineScope()
    val client = remember { LocalLlmBridgeClient() }
    val engine by LocalLlmEngine.state.collectAsState()

    // the store has no observable state: a version counter reloads after every
    // action, and a slow poll picks up worker-thread download completions
    var version by remember { mutableStateOf(0) }
    var snap by remember { mutableStateOf<LocalAiHubController.HubSnapshot?>(null) }
    LaunchedEffect(version) {
        snap = withContext(Dispatchers.IO) { controller.snapshot() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3000)
            version++
        }
    }

    fun refreshed(action: () -> Unit) {
        action()
        version++
    }

    val s = snap
    LocalAiHubNavigationDispatcher(
        discoverModels = s?.discover ?: emptyList(),
        installedModels = s?.installed ?: emptyList(),
        runningModels = s?.running ?: emptyList(),
        downloadTasks = s?.downloads ?: emptyList(),
        onPauseDownload = { id -> refreshed { controller.pause(id) } },
        onResumeDownload = { id -> refreshed { controller.resume(id) } },
        onCancelDownload = { id -> refreshed { controller.cancel(id) } },
        onVerifyDownload = { id -> refreshed { controller.verify(id) } },
        runtimes = s?.runtimes ?: emptyList(),
        onInstallRuntime = { id ->
            // only the LiteRT-LM runtime has a real on-device installer (pkg/localllm)
            if (id == "litertlm") scope.launch { client.installRuntime() }
            else AppToastHelper.showToast("Only the LiteRT-LM runtime installs on this device", ChatToastType.ERROR)
        },
        onUpdateRuntime = { id ->
            if (id == "litertlm") scope.launch { client.installRuntime() }
            else AppToastHelper.showToast("Only the LiteRT-LM runtime updates on this device", ChatToastType.ERROR)
        },
        hosts = s?.hosts ?: emptyList(),
        onPairHost = { h ->
            // honest refusal (matches the bridge's PairHost): no unauthenticated port is ever exposed
            AppToastHelper.showToast("Pairing ${h.label} needs an authenticated host tunnel (not available yet)", ChatToastType.ERROR)
        },
        onRefreshHost = { hostId -> refreshed { controller.refreshHost(hostId) } },
        sources = s?.sources ?: emptyList(),
        onEnableSource = { id -> refreshed { controller.setSourceEnabled(id, true) } },
        onDisableSource = { id -> refreshed { controller.setSourceEnabled(id, false) } },
        litertModels = (s?.litert ?: emptyList()).map { it.copy(running = engine.loadedModel != null) },
        onRunLiteRt = {
            AppToastHelper.showToast("LiteRT models run from a Local chat (Settings → On-device)", ChatToastType.INFO)
        },
        onStopLiteRt = { LocalLlmEngine.unload() }
    )
}

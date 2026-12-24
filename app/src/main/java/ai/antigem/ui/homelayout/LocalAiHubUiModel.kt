package ai.antigem.ui.homelayout

/**
 * Local AI Hub UI structure (spec Feature G §11.1).
 *
 * Main tabs of the Local AI Hub, reachable from the existing AntiGem navigation/Local Models area.
 */
data class LocalAiHubTab(
    val id: String,
    val title: String
)

val LOCAL_AI_HUB_TABS: List<LocalAiHubTab> = listOf(
    LocalAiHubTab(id = "discover", title = "Discover"),
    LocalAiHubTab(id = "installed", title = "Installed"),
    LocalAiHubTab(id = "running", title = "Running"),
    LocalAiHubTab(id = "downloads", title = "Downloads"),
    LocalAiHubTab(id = "runtimes", title = "Runtimes"),
    LocalAiHubTab(id = "hosts", title = "Devices / Hosts"),
    LocalAiHubTab(id = "sources", title = "Sources"),
    LocalAiHubTab(id = "litert", title = "Existing On-device LiteRT")
)

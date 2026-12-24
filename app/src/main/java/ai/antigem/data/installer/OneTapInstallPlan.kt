package ai.antigem.data.installer

/**
 * One-tap install plan phases (spec Feature B §4.2 and Feature G §14).
 *
 * A one-tap install runs through download, verify, install, configure, connect and health check.
 */
enum class OneTapInstallPhase {
    DOWNLOAD,
    VERIFY,
    INSTALL,
    CONFIGURE,
    CONNECT,
    HEALTH_CHECK
}

data class OneTapInstallPlan(
    val packageId: String,
    val phases: List<OneTapInstallPhase>
)

val DEFAULT_ONE_TAP_INSTALL_PHASES: List<OneTapInstallPhase> = listOf(
    OneTapInstallPhase.DOWNLOAD,
    OneTapInstallPhase.VERIFY,
    OneTapInstallPhase.INSTALL,
    OneTapInstallPhase.CONFIGURE,
    OneTapInstallPhase.CONNECT,
    OneTapInstallPhase.HEALTH_CHECK
)

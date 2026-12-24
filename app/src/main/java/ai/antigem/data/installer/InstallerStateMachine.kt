package ai.antigem.data.installer

/**
 * Installer state machine (spec Feature B §4.2).
 *
 * Explicit lifecycle: NOT_INSTALLED → CHECKING → NEEDS_AUTH (if applicable) → DOWNLOADING → VERIFYING → INSTALLING → CONFIGURING → CONNECTING → HEALTH_CHECK → INSTALLED.
 * Failure states: PAUSED, FAILED, UPDATE_AVAILABLE, UNSUPPORTED_ON_DEVICE, NEEDS_REAUTH, DISABLED.
 */
enum class InstallerState {
    NOT_INSTALLED, CHECKING, NEEDS_AUTH, DOWNLOADING, VERIFYING, INSTALLING, CONFIGURING, CONNECTING, HEALTH_CHECK, INSTALLED,
    PAUSED, FAILED, UPDATE_AVAILABLE, UNSUPPORTED_ON_DEVICE, NEEDS_REAUTH, DISABLED
}

val INSTALLER_TRANSITIONS: Map<InstallerState, Set<InstallerState>> = mapOf(
    InstallerState.NOT_INSTALLED to setOf(InstallerState.CHECKING),
    InstallerState.CHECKING to setOf(InstallerState.NEEDS_AUTH, InstallerState.DOWNLOADING),
    InstallerState.NEEDS_AUTH to setOf(InstallerState.DOWNLOADING),
    InstallerState.DOWNLOADING to setOf(InstallerState.VERIFYING),
    InstallerState.VERIFYING to setOf(InstallerState.INSTALLING),
    InstallerState.INSTALLING to setOf(InstallerState.CONFIGURING),
    InstallerState.CONFIGURING to setOf(InstallerState.CONNECTING),
    InstallerState.CONNECTING to setOf(InstallerState.HEALTH_CHECK),
    InstallerState.HEALTH_CHECK to setOf(InstallerState.INSTALLED)
)

/** Failure states are terminal: no transition out of them. */
val TERMINAL_INSTALLER_STATES: Set<InstallerState> = setOf(
    InstallerState.PAUSED, InstallerState.FAILED, InstallerState.UPDATE_AVAILABLE,
    InstallerState.UNSUPPORTED_ON_DEVICE, InstallerState.NEEDS_REAUTH, InstallerState.DISABLED
)

/** Advance a state via an event name; returns null when the transition is not allowed. */
fun advanceInstallerState(current: InstallerState, event: String): InstallerState? {
    if (current in TERMINAL_INSTALLER_STATES) return null
    val allowed = INSTALLER_TRANSITIONS[current] ?: return null
    val next = InstallerState.values().firstOrNull { it.name == event } ?: return null
    return if (allowed.contains(next)) next else null
}

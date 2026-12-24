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
    NOT_INSTALLED to setOf(CHECKING),
    CHECKING to setOf(NEEDS_AUTH, DOWNLOADING),
    NEEDS_AUTH to setOf(DOWNLOADING),
    DOWNLOADING to setOf(VERIFYING),
    VERIFYING to setOf(INSTALLING),
    INSTALLING to setOf(CONFIGURING),
    CONFIGURING to setOf(CONNECTING),
    CONNECTING to setOf(HEALTH_CHECK),
    HEALTH_CHECK to setOf(INSTALLED)
)

/** Failure states are terminal: no transition out of them. */
val TERMINAL_INSTALLER_STATES: Set<InstallerState> = setOf(
    PAUSED, FAILED, UPDATE_AVAILABLE, UNSUPPORTED_ON_DEVICE, NEEDS_REAUTH, DISABLED
)

/** Advance a state via an event name; returns null when the transition is not allowed. */
fun advanceInstallerState(current: InstallerState, event: String): InstallerState? {
    if (current in TERMINAL_INSTALLER_STATES) return null
    val allowed = INSTALLER_TRANSITIONS[current] ?: return null
    val next = InstallerState.values().firstOrNull { it.name == event } ?: return null
    return if (allowed.contains(next)) next else null
}

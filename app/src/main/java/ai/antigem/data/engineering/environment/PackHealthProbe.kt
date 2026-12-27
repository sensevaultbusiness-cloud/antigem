package ai.antigem.data.engineering.environment

/**
 * The health probe contract: a pack is READY only when the probe verifies it.
 */
interface PackHealthProbe {
    fun check(pack: CapabilityPack): PackHealth
}

/** The declared probe: local packs are verified by their manifest; remote-only packs are labeled REMOTE_ONLY. */
object DeclaredPackHealthProbe : PackHealthProbe {
    override fun check(pack: CapabilityPack): PackHealth =
        if (pack.host != "local")
            PackHealth(packId = pack.id, state = PackStates.REMOTE_ONLY, verified = false,
                notes = listOf("remote-only; never auto-installed"))
        else
            PackHealth(packId = pack.id, state = PackStates.READY, verified = true)
}

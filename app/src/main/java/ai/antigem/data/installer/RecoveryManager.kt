package ai.antigem.data.installer

/**
 * Reopen / offline / reboot recovery (spec Feature B §4.3).
 *
 * On startup, read the saved install manifest and verify important executable/config paths;
 * do not reinstall a package that is already intact.
 */
data class InstallManifestRecord(
    val packageId: String,
    val executablePath: String?,
    val configPath: String?,
    val status: String
)

data class RecoveryStatus(
    val packageId: String,
    val isIntact: Boolean,
    val offline: Boolean,
    val note: String?
)

object RecoveryManager {
    fun checkRecovery(record: InstallManifestRecord, executableExists: Boolean, configExists: Boolean): RecoveryStatus {
        val intact = record.executablePath?.let { executableExists } == true &&
            record.configPath?.let { configExists } == true
        return RecoveryStatus(
            packageId = record.packageId,
            isIntact = intact,
            offline = false,
            note = if (intact) null else "Manifest points at a missing path; reinstall required."
        )
    }
}

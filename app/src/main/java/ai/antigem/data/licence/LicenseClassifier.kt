package ai.antigem.data.licence

/**
 * Licence classification (spec Feature G §10.1).
 *
 * Classification is only performed when the licence id/name supports it; values are never inferred
 * from "open weights", "downloadable" or "no API key".
 */
enum class LicenseClass { PERMISSIVE_OSI, CUSTOM_OPEN_WEIGHTS, RESTRICTED_NONCOMMERCIAL, RESEARCH_ONLY, GATED_ACCESS, UNKNOWN }

private val PERMISSIVE_IDS: Set<String> = setOf(
    "MIT", "Apache-2.0", "Apache-2.0-only", "BSD-2-Clause", "BSD-3-Clause", "ISC", "CC0-1.0", "0BSD"
)

private val RESTRICTED_NONCOMMERCIAL_IDS: Set<String> = setOf(
    "CC-BY-NC", "CC-BY-NC-4.0", "CC-BY-NC-SA", "CC-BY-NC-SA-4.0"
)

/** Classify a licence from its identifier (and name as a fallback signal). */
fun classifyLicense(licenseId: String?, licenseName: String?): LicenseClass {
    val id = licenseId?.trim()
    if (id.isNullOrBlank() && (licenseName ?: "").isBlank()) return LicenseClass.UNKNOWN
    val idUpper = (id ?: "").uppercase()
    if (PERMISSIVE_IDS.contains(idUpper)) return LicenseClass.PERMISSIVE_OSI
    if (RESTRICTED_NONCOMMERCIAL_IDS.contains(idUpper)) return LicenseClass.RESTRICTED_NONCOMMERCIAL
    val text = ((licenseId ?: "") + " " + (licenseName ?: "")).lowercase()
    if (text.contains("custom open") || text.contains("open weights") || text.contains("openrail")) return LicenseClass.CUSTOM_OPEN_WEIGHTS
    if (text.contains("gated")) return LicenseClass.GATED_ACCESS
    if (text.contains("research only") || text.contains("non-commercial research")) return LicenseClass.RESEARCH_ONLY
    return LicenseClass.UNKNOWN
}
